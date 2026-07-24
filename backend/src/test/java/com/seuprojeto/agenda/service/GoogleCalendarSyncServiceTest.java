package com.seuprojeto.agenda.service;

import com.seuprojeto.agenda.config.GoogleCalendarProperties;
import com.seuprojeto.agenda.integration.googlecalendar.GoogleCalendarAuthClient;
import com.seuprojeto.agenda.integration.googlecalendar.GoogleCalendarClient;
import com.seuprojeto.agenda.model.Agendamento;
import com.seuprojeto.agenda.model.AgendamentoStatus;
import com.seuprojeto.agenda.model.Cliente;
import com.seuprojeto.agenda.model.Estabelecimento;
import com.seuprojeto.agenda.model.Profissional;
import com.seuprojeto.agenda.model.Servico;
import com.seuprojeto.agenda.repository.AgendamentoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleCalendarSyncServiceTest {

    @Mock
    private GoogleCalendarAuthClient authClient;
    @Mock
    private GoogleCalendarClient calendarClient;
    @Mock
    private AgendamentoRepository agendamentoRepository;
    @Mock
    private EstabelecimentoService estabelecimentoService;
    @Mock
    private ServicoService servicoService;
    @Mock
    private ProfissionalService profissionalService;
    @Mock
    private ClienteService clienteService;

    private GoogleCalendarProperties properties;
    private GoogleCalendarSyncService service;

    @BeforeEach
    void setup() {
        properties = new GoogleCalendarProperties();
        properties.setEnabled(true);
        properties.setFailOnError(true);

        service = new GoogleCalendarSyncService(
                properties,
                authClient,
                calendarClient,
                agendamentoRepository,
                estabelecimentoService,
                servicoService,
                profissionalService,
                clienteService
        );
    }

    @Test
    void shouldCreateGoogleEventAndPersistEventId() {
        Agendamento agendamento = new Agendamento();
        agendamento.setId("a1");
        agendamento.setEstabelecimentoId("e1");
        agendamento.setClienteId("c1");
        agendamento.setProfissionalId("p1");
        agendamento.setServicoId("s1");
        agendamento.setDataHoraInicio(LocalDateTime.of(2026, 7, 24, 10, 0));
        agendamento.setDataHoraFim(LocalDateTime.of(2026, 7, 24, 10, 30));
        agendamento.setStatus(AgendamentoStatus.AGENDADO);

        Estabelecimento estabelecimento = new Estabelecimento();
        estabelecimento.setId("e1");
        estabelecimento.setGoogleCalendarSyncAtivo(true);
        estabelecimento.setGoogleCalendarId("primary");
        estabelecimento.setGoogleRefreshToken("refresh");
        estabelecimento.setTimezone("America/Sao_Paulo");

        Servico servico = new Servico();
        servico.setNome("Corte");

        Profissional profissional = new Profissional();
        profissional.setNome("Ana");

        Cliente cliente = new Cliente();
        cliente.setNome("Joao");
        cliente.setWhatsapp("+5511999999999");

        when(estabelecimentoService.findById("e1")).thenReturn(estabelecimento);
        when(servicoService.findById("s1")).thenReturn(servico);
        when(profissionalService.findById("p1")).thenReturn(profissional);
        when(clienteService.findById("c1")).thenReturn(cliente);
        when(authClient.obterAccessToken("refresh")).thenReturn("token");
        when(calendarClient.criarEvento(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn("evt-1");

        service.sincronizarAgendamento(agendamento);

        ArgumentCaptor<Agendamento> captor = ArgumentCaptor.forClass(Agendamento.class);
        verify(agendamentoRepository).save(captor.capture());
        assertEquals("evt-1", captor.getValue().getGoogleCalendarEventId());
    }

    @Test
    void shouldNotCallGoogleWhenFeatureIsDisabled() {
        properties.setEnabled(false);
        service.sincronizarAgendamento(new Agendamento());

        verifyNoInteractions(estabelecimentoService, authClient, calendarClient, agendamentoRepository);
    }
}


