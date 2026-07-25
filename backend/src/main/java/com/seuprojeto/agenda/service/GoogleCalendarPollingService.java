package com.seuprojeto.agenda.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.seuprojeto.agenda.config.GoogleCalendarProperties;
import com.seuprojeto.agenda.integration.googlecalendar.GoogleCalendarAuthClient;
import com.seuprojeto.agenda.integration.googlecalendar.GoogleCalendarClient;
import com.seuprojeto.agenda.model.Agendamento;
import com.seuprojeto.agenda.model.AgendamentoStatus;
import com.seuprojeto.agenda.model.Estabelecimento;
import com.seuprojeto.agenda.repository.AgendamentoRepository;
import com.seuprojeto.agenda.repository.EstabelecimentoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
public class GoogleCalendarPollingService {

    private static final DateTimeFormatter RFC3339 = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final GoogleCalendarProperties properties;
    private final GoogleCalendarAuthClient authClient;
    private final GoogleCalendarClient calendarClient;
    private final EstabelecimentoRepository estabelecimentoRepository;
    private final AgendamentoRepository agendamentoRepository;

    public GoogleCalendarPollingService(GoogleCalendarProperties properties,
                                        GoogleCalendarAuthClient authClient,
                                        GoogleCalendarClient calendarClient,
                                        EstabelecimentoRepository estabelecimentoRepository,
                                        AgendamentoRepository agendamentoRepository) {
        this.properties = properties;
        this.authClient = authClient;
        this.calendarClient = calendarClient;
        this.estabelecimentoRepository = estabelecimentoRepository;
        this.agendamentoRepository = agendamentoRepository;
    }

    public void executarPolling() {
        if (!properties.isEnabled() || !properties.isPollingEnabled()) {
            return;
        }

        List<Estabelecimento> estabelecimentos = estabelecimentoRepository.findByGoogleCalendarSyncAtivoTrue();
        log.info("Google Calendar polling iniciado para {} estabelecimentos", estabelecimentos.size());

        for (Estabelecimento estab : estabelecimentos) {
            try {
                processarEstabelecimento(estab);
            } catch (Exception ex) {
                log.warn("Falha no polling Google Calendar para estabelecimentoId={}. Continuando para o proximo.",
                        estab.getId(), ex);
            }
        }
    }

    private void processarEstabelecimento(Estabelecimento estab) {
        if (isBlank(estab.getGoogleRefreshToken()) || isBlank(estab.getGoogleCalendarId())) {
            return;
        }

        ZoneId zone = resolveZone(estab.getTimezone());
        ZoneId utc = ZoneId.of("UTC");

        // Delta: usa último sync (em UTC) ou últimas 24h como fallback seguro
        LocalDateTime ultimaSyncUTC = estab.getGoogleCalendarUltimaSyncEm();
        if (ultimaSyncUTC == null) {
            ultimaSyncUTC = LocalDateTime.now(utc).minusHours(24);
        }

        // Converte para RFC3339 em UTC para enviar ao Google
        String updatedMinIso = ultimaSyncUTC.atZone(utc).format(RFC3339);
        LocalDateTime agoraUTC = LocalDateTime.now(utc);

        log.info("Polling Google Calendar. estabelecimentoId={} updatedMin={}", estab.getId(), updatedMinIso);

        String accessToken = authClient.obterAccessToken(estab.getGoogleRefreshToken());
        List<JsonNode> eventos = calendarClient.listEventosAtualizados(accessToken, estab.getGoogleCalendarId(), updatedMinIso);

        log.info("Polling encontrou {} eventos atualizados. estabelecimentoId={}", eventos.size(), estab.getId());

        for (JsonNode evento : eventos) {
            try {
                processarEvento(evento, zone);
            } catch (Exception ex) {
                log.warn("Falha ao processar evento Google Calendar. eventId={} estabelecimentoId={}",
                        evento.path("id").asText("?"), estab.getId(), ex);
            }
        }

        // Atualiza timestamp do último polling com sucesso (em UTC)
        estab.setGoogleCalendarUltimaSyncEm(agoraUTC);
        estabelecimentoRepository.save(estab);
    }

    private void processarEvento(JsonNode evento, ZoneId zone) {
        String eventId = evento.path("id").asText(null);
        if (isBlank(eventId)) return;

        String status = evento.path("status").asText("confirmed");
        boolean cancelado = "cancelled".equals(status);

        Optional<Agendamento> agendamentoOpt = agendamentoRepository.findByGoogleCalendarEventId(eventId);

        if (agendamentoOpt.isEmpty()) {
            // Evento criado diretamente no Google Calendar — não temos como mapear
            // cliente/serviço/profissional sem dados adicionais, então ignoramos criações externas
            if (!cancelado) {
                log.debug("Evento Google Calendar sem agendamento correspondente ignorado. eventId={}", eventId);
            }
            return;
        }

        Agendamento agendamento = agendamentoOpt.get();

        if (cancelado) {
            if (agendamento.getStatus() != AgendamentoStatus.CANCELADO) {
                agendamento.setStatus(AgendamentoStatus.CANCELADO);
                agendamentoRepository.save(agendamento);
                log.info("Agendamento cancelado via Google Calendar. agendamentoId={} eventId={}",
                        agendamento.getId(), eventId);
            }
            return;
        }

        // Verifica se horário foi alterado
        String inicioStr = evento.path("start").path("dateTime").asText(null);
        String fimStr = evento.path("end").path("dateTime").asText(null);

        if (isBlank(inicioStr) || isBlank(fimStr)) {
            // Evento de dia inteiro — ignorar para agendamentos com hora
            return;
        }

        LocalDateTime novoInicio = ZonedDateTime.parse(inicioStr).withZoneSameInstant(zone).toLocalDateTime();
        LocalDateTime novoFim = ZonedDateTime.parse(fimStr).withZoneSameInstant(zone).toLocalDateTime();

        boolean horarioAlterado = !novoInicio.equals(agendamento.getDataHoraInicio())
                || !novoFim.equals(agendamento.getDataHoraFim());

        if (horarioAlterado) {
            log.info("Horario alterado via Google Calendar. agendamentoId={} de={}-{} para={}-{}",
                    agendamento.getId(),
                    agendamento.getDataHoraInicio(), agendamento.getDataHoraFim(),
                    novoInicio, novoFim);

            agendamento.setDataHoraInicio(novoInicio);
            agendamento.setDataHoraFim(novoFim);
            // Concorrência aceita conforme requisito: se o estabelecimento moveu no Google,
            // não valida conflitos — aceita mesmo que haja sobreposição.
            if (agendamento.getStatus() == AgendamentoStatus.CANCELADO) {
                agendamento.setStatus(AgendamentoStatus.REAGENDADO);
            }
            agendamentoRepository.save(agendamento);
            log.info("Agendamento atualizado via polling Google Calendar. agendamentoId={}", agendamento.getId());
        }
    }

    private ZoneId resolveZone(String timezone) {
        if (isBlank(timezone)) return ZoneId.of("America/Sao_Paulo");
        try {
            return ZoneId.of(timezone);
        } catch (Exception ignored) {
            return ZoneId.of("America/Sao_Paulo");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

