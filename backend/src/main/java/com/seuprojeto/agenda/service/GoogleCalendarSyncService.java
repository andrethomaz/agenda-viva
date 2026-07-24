package com.seuprojeto.agenda.service;

import com.seuprojeto.agenda.config.GoogleCalendarProperties;
import com.seuprojeto.agenda.exception.IntegrationException;
import com.seuprojeto.agenda.integration.googlecalendar.GoogleCalendarAuthClient;
import com.seuprojeto.agenda.integration.googlecalendar.GoogleCalendarClient;
import com.seuprojeto.agenda.model.Agendamento;
import com.seuprojeto.agenda.model.Cliente;
import com.seuprojeto.agenda.model.Estabelecimento;
import com.seuprojeto.agenda.model.Profissional;
import com.seuprojeto.agenda.model.Servico;
import com.seuprojeto.agenda.repository.AgendamentoRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
public class GoogleCalendarSyncService {

    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final GoogleCalendarProperties properties;
    private final GoogleCalendarAuthClient authClient;
    private final GoogleCalendarClient calendarClient;
    private final AgendamentoRepository agendamentoRepository;
    private final EstabelecimentoService estabelecimentoService;
    private final ServicoService servicoService;
    private final ProfissionalService profissionalService;
    private final ClienteService clienteService;

    public GoogleCalendarSyncService(GoogleCalendarProperties properties,
                                     GoogleCalendarAuthClient authClient,
                                     GoogleCalendarClient calendarClient,
                                     AgendamentoRepository agendamentoRepository,
                                     EstabelecimentoService estabelecimentoService,
                                     ServicoService servicoService,
                                     ProfissionalService profissionalService,
                                     ClienteService clienteService) {
        this.properties = properties;
        this.authClient = authClient;
        this.calendarClient = calendarClient;
        this.agendamentoRepository = agendamentoRepository;
        this.estabelecimentoService = estabelecimentoService;
        this.servicoService = servicoService;
        this.profissionalService = profissionalService;
        this.clienteService = clienteService;
    }

    public void sincronizarAgendamento(Agendamento agendamento) {
        if (!properties.isEnabled()) {
            log.info("Google Calendar sync desabilitado. agendamentoId={}", agendamento.getId());
            return;
        }

        try {
            Estabelecimento estabelecimento = estabelecimentoService.findById(agendamento.getEstabelecimentoId());
            if (!estabelecimento.isGoogleCalendarSyncAtivo()
                    || isBlank(estabelecimento.getGoogleCalendarId())
                    || isBlank(estabelecimento.getGoogleRefreshToken())) {
                log.info("Google Calendar nao vinculado para estabelecimentoId={}. agendamentoId={}",
                        agendamento.getEstabelecimentoId(), agendamento.getId());
                return;
            }

            Servico servico = servicoService.findById(agendamento.getServicoId());
            Profissional profissional = profissionalService.findById(agendamento.getProfissionalId());
            Cliente cliente = clienteService.findById(agendamento.getClienteId());

            String accessToken = authClient.obterAccessToken(estabelecimento.getGoogleRefreshToken());
            ZoneId zone = resolveZone(estabelecimento.getTimezone());
            String timezone = zone.getId();

            String resumo = "Agendamento - " + servico.getNome();
            String descricao = String.format(
                    "Cliente: %s\nProfissional: %s\nServico: %s\nTelefone: %s\nStatus: %s",
                    nullSafe(cliente.getNome()),
                    nullSafe(profissional.getNome()),
                    nullSafe(servico.getNome()),
                    nullSafe(cliente.getWhatsapp()),
                    agendamento.getStatus()
            );

            String inicioIso = agendamento.getDataHoraInicio().atZone(zone).format(DATE_TIME_FORMATTER);
            String fimIso = agendamento.getDataHoraFim().atZone(zone).format(DATE_TIME_FORMATTER);

            if (isBlank(agendamento.getGoogleCalendarEventId())) {
                String eventId = calendarClient.criarEvento(
                        accessToken,
                        estabelecimento.getGoogleCalendarId(),
                        resumo,
                        descricao,
                        inicioIso,
                        fimIso,
                        timezone
                );
                agendamento.setGoogleCalendarEventId(eventId);
                agendamentoRepository.save(agendamento);
                log.info("Evento Google Calendar criado. agendamentoId={} eventId={}", agendamento.getId(), eventId);
            } else {
                calendarClient.atualizarEvento(
                        accessToken,
                        estabelecimento.getGoogleCalendarId(),
                        agendamento.getGoogleCalendarEventId(),
                        resumo,
                        descricao,
                        inicioIso,
                        fimIso,
                        timezone
                );
                log.info("Evento Google Calendar atualizado. agendamentoId={} eventId={}",
                        agendamento.getId(), agendamento.getGoogleCalendarEventId());
            }
        } catch (Exception ex) {
            tratarErro("sincronizar", agendamento, ex);
        }
    }

    public void removerAgendamento(Agendamento agendamento) {
        if (!properties.isEnabled() || isBlank(agendamento.getGoogleCalendarEventId())) {
            log.info("Remocao Google Calendar ignorada. agendamentoId={} enabled={} eventIdPresente={}",
                    agendamento.getId(), properties.isEnabled(), !isBlank(agendamento.getGoogleCalendarEventId()));
            return;
        }

        try {
            Estabelecimento estabelecimento = estabelecimentoService.findById(agendamento.getEstabelecimentoId());
            if (!estabelecimento.isGoogleCalendarSyncAtivo()
                    || isBlank(estabelecimento.getGoogleCalendarId())
                    || isBlank(estabelecimento.getGoogleRefreshToken())) {
                log.info("Google Calendar nao vinculado para remocao. estabelecimentoId={} agendamentoId={}",
                        agendamento.getEstabelecimentoId(), agendamento.getId());
                return;
            }

            String accessToken = authClient.obterAccessToken(estabelecimento.getGoogleRefreshToken());
            calendarClient.removerEvento(accessToken, estabelecimento.getGoogleCalendarId(), agendamento.getGoogleCalendarEventId());
            agendamento.setGoogleCalendarEventId(null);
            agendamentoRepository.save(agendamento);
            log.info("Evento Google Calendar removido. agendamentoId={}", agendamento.getId());
        } catch (Exception ex) {
            tratarErro("remover", agendamento, ex);
        }
    }

    private void tratarErro(String operacao, Agendamento agendamento, Exception ex) {
        String mensagem = String.format("Falha ao %s agendamento %s no Google Calendar", operacao, agendamento.getId());
        if (properties.isFailOnError()) {
            throw new IntegrationException(mensagem, ex);
        }
        log.warn(mensagem, ex);
    }

    private ZoneId resolveZone(String timezone) {
        if (isBlank(timezone)) {
            return ZoneId.of("America/Sao_Paulo");
        }
        try {
            return ZoneId.of(timezone);
        } catch (Exception ignored) {
            return ZoneId.of("America/Sao_Paulo");
        }
    }

    private String nullSafe(String value) {
        return value == null ? "-" : value;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

