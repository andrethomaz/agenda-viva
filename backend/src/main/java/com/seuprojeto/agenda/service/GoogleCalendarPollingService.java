package com.seuprojeto.agenda.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.seuprojeto.agenda.config.GoogleCalendarProperties;
import com.seuprojeto.agenda.integration.googlecalendar.GoogleCalendarAuthClient;
import com.seuprojeto.agenda.integration.googlecalendar.GoogleCalendarClient;
import com.seuprojeto.agenda.model.Agendamento;
import com.seuprojeto.agenda.model.AgendamentoStatus;
import com.seuprojeto.agenda.model.Estabelecimento;
import com.seuprojeto.agenda.model.TravaAgenda;
import com.seuprojeto.agenda.repository.AgendamentoRepository;
import com.seuprojeto.agenda.repository.EstabelecimentoRepository;
import com.seuprojeto.agenda.repository.TravaAgendaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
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
    private static final String PREFIXO_TRAVA = "TRAVA";

    private final GoogleCalendarProperties properties;
    private final GoogleCalendarAuthClient authClient;
    private final GoogleCalendarClient calendarClient;
    private final EstabelecimentoRepository estabelecimentoRepository;
    private final AgendamentoRepository agendamentoRepository;
    private final TravaAgendaRepository travaAgendaRepository;

    public GoogleCalendarPollingService(GoogleCalendarProperties properties,
                                        GoogleCalendarAuthClient authClient,
                                        GoogleCalendarClient calendarClient,
                                        EstabelecimentoRepository estabelecimentoRepository,
                                        AgendamentoRepository agendamentoRepository,
                                        TravaAgendaRepository travaAgendaRepository) {
        this.properties = properties;
        this.authClient = authClient;
        this.calendarClient = calendarClient;
        this.estabelecimentoRepository = estabelecimentoRepository;
        this.agendamentoRepository = agendamentoRepository;
        this.travaAgendaRepository = travaAgendaRepository;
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
                processarEvento(estab, evento, zone);
            } catch (Exception ex) {
                log.warn("Falha ao processar evento Google Calendar. eventId={} estabelecimentoId={}",
                        evento.path("id").asText("?"), estab.getId(), ex);
            }
        }

        // Atualiza timestamp do último polling com sucesso (em UTC)
        estab.setGoogleCalendarUltimaSyncEm(agoraUTC);
        estabelecimentoRepository.save(estab);
    }

    private void processarEvento(Estabelecimento estab, JsonNode evento, ZoneId zone) {
        String eventId = evento.path("id").asText(null);
        if (isBlank(eventId)) return;

        String status = evento.path("status").asText("confirmed");
        boolean cancelado = "cancelled".equals(status);

        Optional<Agendamento> agendamentoOpt = agendamentoRepository.findByGoogleCalendarEventId(eventId);

        if (agendamentoOpt.isEmpty()) {
            processarEventoTrava(estab, evento, zone, eventId, cancelado);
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

    private void processarEventoTrava(Estabelecimento estab,
                                      JsonNode evento,
                                      ZoneId zone,
                                      String eventId,
                                      boolean cancelado) {
        Optional<TravaAgenda> travaExistente = travaAgendaRepository
                .findByEstabelecimentoIdAndGoogleCalendarEventId(estab.getId(), eventId);

        String summary = evento.path("summary").asText("");
        boolean eventoEhTrava = ehEventoTrava(summary);

        // Se evento foi cancelado ou deixou de ser trava, removemos a trava previamente sincronizada.
        if (cancelado || !eventoEhTrava) {
            travaExistente.ifPresent(trava -> {
                travaAgendaRepository.delete(trava);
                log.info("Trava removida via Google Calendar. estabelecimentoId={} eventId={} travaId={}",
                        estab.getId(), eventId, trava.getId());
            });
            return;
        }

        LocalDateTime inicio = extrairDataHoraEvento(evento.path("start"), zone, false);
        LocalDateTime fim = extrairDataHoraEvento(evento.path("end"), zone, true);
        if (inicio == null || fim == null || !fim.isAfter(inicio)) {
            log.warn("Evento de trava com periodo invalido ignorado. estabelecimentoId={} eventId={}", estab.getId(), eventId);
            return;
        }

        String motivo = extrairMotivoTrava(summary);

        TravaAgenda trava = travaExistente.orElseGet(TravaAgenda::new);
        trava.setEstabelecimentoId(estab.getId());
        trava.setGoogleCalendarEventId(eventId);
        trava.setInicio(inicio);
        trava.setFim(fim);
        trava.setMotivo(motivo);
        travaAgendaRepository.save(trava);

        if (travaExistente.isPresent()) {
            log.info("Trava atualizada via Google Calendar. estabelecimentoId={} eventId={} travaId={}",
                    estab.getId(), eventId, trava.getId());
        } else {
            log.info("Trava criada via Google Calendar. estabelecimentoId={} eventId={} travaId={}",
                    estab.getId(), eventId, trava.getId());
        }
    }

    private boolean ehEventoTrava(String summary) {
        if (isBlank(summary)) {
            return false;
        }
        String normalized = summary.trim().toUpperCase();
        return normalized.equals(PREFIXO_TRAVA) || normalized.startsWith(PREFIXO_TRAVA + ":");
    }

    private String extrairMotivoTrava(String summary) {
        if (isBlank(summary)) {
            return "Trava sincronizada do Google Calendar";
        }
        String trimmed = summary.trim();
        int idx = trimmed.indexOf(':');
        if (idx < 0 || idx == trimmed.length() - 1) {
            return "Trava sincronizada do Google Calendar";
        }
        return trimmed.substring(idx + 1).trim();
    }

    private LocalDateTime extrairDataHoraEvento(JsonNode bloco, ZoneId zone, boolean isEnd) {
        String dateTime = bloco.path("dateTime").asText(null);
        if (!isBlank(dateTime)) {
            return ZonedDateTime.parse(dateTime).withZoneSameInstant(zone).toLocalDateTime();
        }

        String date = bloco.path("date").asText(null);
        if (!isBlank(date)) {
            LocalDate localDate = LocalDate.parse(date);
            if (isEnd) {
                // Google envia end.date em eventos all-day como limite exclusivo.
                return localDate.atStartOfDay().minusSeconds(1);
            }
            return localDate.atStartOfDay();
        }

        return null;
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

