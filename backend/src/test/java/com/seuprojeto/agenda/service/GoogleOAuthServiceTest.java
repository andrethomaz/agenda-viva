package com.seuprojeto.agenda.service;

import com.seuprojeto.agenda.config.GoogleCalendarProperties;
import com.seuprojeto.agenda.exception.IntegrationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.reactive.function.client.WebClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GoogleOAuthServiceTest {

    @Mock
    private WebClient webClient;
    @Mock
    private EstabelecimentoService estabelecimentoService;

    private GoogleCalendarProperties properties;
    private GoogleOAuthService service;

    @BeforeEach
    void setup() {
        properties = new GoogleCalendarProperties();
        properties.setEnabled(true);
        properties.setClientId("test-client-id");
        properties.setClientSecret("test-client-secret");
        properties.setRedirectUri("https://localhost:8080/api/google/oauth/callback");

        service = new GoogleOAuthService(webClient, properties, estabelecimentoService);
    }

    @Test
    void shouldGerarUrlAutorizacaoComEstabelecimentoId() {
        String url = service.gerarUrlAutorizacao("estab-123");

        assertNotNull(url);
        assertTrue(url.contains("client_id=test-client-id"));
        assertTrue(url.contains("scope=https://www.googleapis.com/auth/calendar"));
        assertTrue(url.contains("access_type=offline"));
        assertTrue(url.contains("prompt=consent"));
        assertTrue(url.contains("state=estab-123"));
    }

    @Test
    void shouldLancarExcecaoQuandoClientIdAusente() {
        properties.setClientId(null);

        assertThrows(IntegrationException.class, () -> service.gerarUrlAutorizacao("estab-123"));
    }

    @Test
    void shouldLancarExcecaoQuandoRedirectUriAusente() {
        properties.setRedirectUri(null);

        assertThrows(IntegrationException.class, () -> service.gerarUrlAutorizacao("estab-123"));
    }

    @Test
    void shouldLancarExcecaoQuandoCodeAusenteNoCallback() {
        assertThrows(IntegrationException.class, () -> service.processarCallback(null, "estab-123"));
    }

    @Test
    void shouldLancarExcecaoQuandoStateAusenteNoCallback() {
        assertThrows(IntegrationException.class, () -> service.processarCallback("code", null));
    }

    @Test
    void shouldValidarQuandoEstabelecimentoNaoExiste() {
        when(estabelecimentoService.findById("estab-123"))
                .thenThrow(new RuntimeException("Estabelecimento nao encontrado"));

        assertThrows(RuntimeException.class, () -> service.processarCallback("code", "estab-123"));
    }
}


