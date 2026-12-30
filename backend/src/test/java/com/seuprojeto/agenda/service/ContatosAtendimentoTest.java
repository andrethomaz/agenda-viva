package com.seuprojeto.agenda.service;

import com.seuprojeto.agenda.dto.ContatosAtendimentoRequest;
import com.seuprojeto.agenda.exception.ResourceNotFoundException;
import com.seuprojeto.agenda.mapper.EstabelecimentoMapper;
import com.seuprojeto.agenda.model.ConversaEstado;
import com.seuprojeto.agenda.model.Estabelecimento;
import com.seuprojeto.agenda.model.WhatsAppCanal;
import com.seuprojeto.agenda.repository.*;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ContatosAtendimentoTest {
    @Test
    void validaOsQuatroLinksOpcionais() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            ContatosAtendimentoRequest request = new ContatosAtendimentoRequest();
            assertTrue(validator.validate(request).isEmpty());
            request.setLinkWhatsappAtendente("https://wa.me/5511999999999");
            request.setLinkTelegramAtendente("https://t.me/atendente_exemplo");
            request.setLinkInstagramAtendente("https://ig.me/m/atendente.exemplo");
            request.setLinkFacebookAtendente("https://m.me/pagina.exemplo");
            assertTrue(validator.validate(request).isEmpty());
            request.setLinkWhatsappAtendente("https://wa.me.evil.example/5511999999999");
            request.setLinkTelegramAtendente("https://t.me/usuario\ntexto");
            request.setLinkInstagramAtendente("https://instagram.com/atendente.exemplo");
            request.setLinkFacebookAtendente("https://m.me/pagina/exemplo");
            assertEquals(4, validator.validate(request).size());
            request.setLinkWhatsappAtendente("");
            request.setLinkTelegramAtendente("");
            request.setLinkInstagramAtendente("");
            request.setLinkFacebookAtendente("");
            assertTrue(validator.validate(request).isEmpty());
        }
    }

    @Test
    void salvaERemoveContatosSomenteDoEstabelecimentoInformado() {
        EstabelecimentoRepository repository = mock(EstabelecimentoRepository.class);
        AuditoriaService auditoria = mock(AuditoriaService.class);
        EstabelecimentoService service = new EstabelecimentoService(repository, new EstabelecimentoMapper(), auditoria);
        Estabelecimento estabelecimento = new Estabelecimento();
        estabelecimento.setId("A");
        when(repository.findById("A")).thenReturn(Optional.of(estabelecimento));
        when(repository.save(any(Estabelecimento.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ContatosAtendimentoRequest request = new ContatosAtendimentoRequest();
        request.setLinkWhatsappAtendente("https://wa.me/5511999999999");
        request.setLinkTelegramAtendente("https://t.me/atendente_exemplo");
        request.setLinkInstagramAtendente("https://ig.me/m/atendente.exemplo");
        request.setLinkFacebookAtendente("https://m.me/pagina.exemplo");

        Estabelecimento salvo = service.atualizarContatosAtendimento("A", request);
        assertEquals(request.getLinkWhatsappAtendente(), salvo.getLinkWhatsappAtendente());
        assertEquals(request.getLinkTelegramAtendente(), salvo.getLinkTelegramAtendente());
        assertEquals(request.getLinkInstagramAtendente(), salvo.getLinkInstagramAtendente());
        assertEquals(request.getLinkFacebookAtendente(), salvo.getLinkFacebookAtendente());
        request.setLinkWhatsappAtendente(null);
        request.setLinkTelegramAtendente("");
        request.setLinkInstagramAtendente(null);
        request.setLinkFacebookAtendente("");
        service.atualizarContatosAtendimento("A", request);
        assertNull(salvo.getLinkWhatsappAtendente());
        assertNull(salvo.getLinkTelegramAtendente());
        assertNull(salvo.getLinkInstagramAtendente());
        assertNull(salvo.getLinkFacebookAtendente());
        assertThrows(ResourceNotFoundException.class, () -> service.atualizarContatosAtendimento("B", request));
        verify(repository, times(2)).save(estabelecimento);
    }

    @Test
    void enviaSomenteOsLinksConfiguradosOuAvisoQuandoAusentes() {
        WhatsAppMessageService mensagens = mock(WhatsAppMessageService.class);
        EstabelecimentoService estabelecimentos = mock(EstabelecimentoService.class);
        WhatsAppRespostaAutomaticaService respostas = new WhatsAppRespostaAutomaticaService(mensagens, estabelecimentos);
        WhatsAppCanal canal = new WhatsAppCanal();
        Estabelecimento a = new Estabelecimento();
        a.setLinkWhatsappAtendente("https://wa.me/5511999999999");
        a.setLinkTelegramAtendente("https://t.me/atendente_exemplo");
        a.setLinkInstagramAtendente("https://ig.me/m/atendente.exemplo");
        a.setLinkFacebookAtendente("https://m.me/pagina.exemplo");
        Estabelecimento b = new Estabelecimento();
        when(estabelecimentos.findById("A")).thenReturn(a);
        when(estabelecimentos.findById("B")).thenReturn(b);

        respostas.enviarMenuAtendente(canal, "cliente", "destino", "A");
        respostas.enviarMenuAtendente(canal, "cliente", "destino", "B");
        ArgumentCaptor<String> textos = ArgumentCaptor.forClass(String.class);
        verify(mensagens, times(2)).enviarTexto(eq(canal), eq("cliente"), eq("destino"), textos.capture(), eq("ENVIADA"));
        assertTrue(textos.getAllValues().get(0).contains(a.getLinkWhatsappAtendente()));
        assertTrue(textos.getAllValues().get(0).contains(a.getLinkTelegramAtendente()));
        assertTrue(textos.getAllValues().get(0).contains(a.getLinkInstagramAtendente()));
        assertTrue(textos.getAllValues().get(0).contains(a.getLinkFacebookAtendente()));
        assertTrue(textos.getAllValues().get(1).contains("Nenhum contato"));
        assertFalse(textos.getAllValues().get(1).contains("wa.me"));

        a.setLinkTelegramAtendente(null);
        respostas.enviarMenuAtendente(canal, "cliente", "destino", "A");
        verify(mensagens, times(3)).enviarTexto(eq(canal), eq("cliente"), eq("destino"), textos.capture(), eq("ENVIADA"));
        String ultimoTexto = textos.getValue();
        assertTrue(ultimoTexto.contains("wa.me"));
        assertFalse(ultimoTexto.contains("Telegram:"));

        a.setLinkWhatsappAtendente(null);
        a.setLinkTelegramAtendente("https://t.me/atendente_exemplo");
        respostas.enviarMenuAtendente(canal, "cliente", "destino", "A");
        verify(mensagens, times(4)).enviarTexto(eq(canal), eq("cliente"), eq("destino"), textos.capture(), eq("ENVIADA"));
        assertTrue(textos.getValue().contains("Telegram:"));
        assertFalse(textos.getValue().contains("WhatsApp:"));

        a.setLinkTelegramAtendente(null);
        a.setLinkInstagramAtendente(null);
        a.setLinkFacebookAtendente("https://m.me/pagina.exemplo");
        respostas.enviarMenuAtendente(canal, "cliente", "destino", "A");
        verify(mensagens, times(5)).enviarTexto(eq(canal), eq("cliente"), eq("destino"), textos.capture(), eq("ENVIADA"));
        assertTrue(textos.getValue().contains("Facebook Messenger:"));
        assertFalse(textos.getValue().contains("Instagram:"));
    }

    @Test
    void opcaoAtendentePreservaEtapaEPermiteRetomar() {
        ConversaEstadoRepository estados = mock(ConversaEstadoRepository.class);
        WhatsAppRespostaAutomaticaService respostas = mock(WhatsAppRespostaAutomaticaService.class);
        WhatsAppFluxoAgendamentoService fluxo = new WhatsAppFluxoAgendamentoService(estados,
            mock(ServicoRepository.class), mock(ProfissionalRepository.class), mock(HorarioFuncionamentoRepository.class),
            mock(AgendamentoRepository.class), mock(EstabelecimentoService.class), mock(DisponibilidadeService.class),
            mock(AgendamentoService.class), respostas);
        ConversaEstado estado = new ConversaEstado();
        estado.setEstabelecimentoId("A");
        estado.setClienteId("cliente");
        estado.setEtapa("INICIAL");
        estado.setUltimaAtualizacao(LocalDateTime.now());
        estado.setDadosTemporarios(new HashMap<>());
        when(estados.findByEstabelecimentoIdAndClienteId("A", "cliente")).thenReturn(Optional.of(estado));
        WhatsAppCanal canal = new WhatsAppCanal();

        fluxo.processarResposta("A", "cliente", "Nome", "destino", canal, "0");
        assertEquals("ATENDENTE", estado.getEtapa());
        assertEquals("INICIAL", estado.getDadosTemporarios().get("etapaRetorno"));
        verify(respostas).enviarMenuAtendente(canal, "cliente", "destino", "A");
        fluxo.processarResposta("A", "cliente", "Nome", "destino", canal, "duvida");
        verify(respostas, times(2)).enviarMenuAtendente(canal, "cliente", "destino", "A");
        fluxo.processarResposta("A", "cliente", "Nome", "destino", canal, "1");
        assertEquals("INICIAL", estado.getEtapa());
        verify(respostas).enviarMenuPrincipal(canal, "cliente", "Nome", "destino", "A");

        fluxo.processarResposta("A", "cliente", "Nome", "destino", canal, "0");
        fluxo.processarResposta("A", "cliente", "Nome", "destino", canal, "2");
        assertEquals("INICIAL", estado.getEtapa());
        assertTrue(estado.getDadosTemporarios().isEmpty());
        verify(respostas).enviarMensagemEncerramentoAtendimento(canal, "cliente", "destino");
    }
}

