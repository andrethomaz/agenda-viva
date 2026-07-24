package com.seuprojeto.agenda.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.seuprojeto.agenda.config.GoogleCalendarProperties;
import com.seuprojeto.agenda.dto.GoogleCalendarVinculoRequest;
import com.seuprojeto.agenda.exception.IntegrationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

@Slf4j
@Service
public class GoogleOAuthService {

    private final WebClient webClient;
    private final GoogleCalendarProperties properties;
    private final EstabelecimentoService estabelecimentoService;

    public GoogleOAuthService(WebClient webClient,
                            GoogleCalendarProperties properties,
                            EstabelecimentoService estabelecimentoService) {
        this.webClient = webClient;
        this.properties = properties;
        this.estabelecimentoService = estabelecimentoService;
    }

    public String gerarUrlAutorizacao(String estabelecimentoId) {
        String redirectUri = properties.getRedirectUri();
        if (isBlank(properties.getClientId())) {
            throw new IntegrationException("Google Calendar nao configurado: clientId ausente");
        }
        if (isBlank(redirectUri)) {
            throw new IntegrationException("Google Calendar nao configurado: redirectUri ausente");
        }

        return UriComponentsBuilder.fromHttpUrl("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", properties.getClientId())
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", "https://www.googleapis.com/auth/calendar")
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("state", estabelecimentoId)
                .toUriString();
    }

    public void processarCallback(String code, String state) {
        log.info("Processando callback do Google Calendar. code={} state={}", code, state);
        if (isBlank(code)) {
            throw new IntegrationException("Codigo de autorizacao ausente");
        }
        if (isBlank(state)) {
            throw new IntegrationException("Estado da autorizacao ausente");
        }

        estabelecimentoService.findById(state);

        String refreshToken = trocarCodigoPorRefreshToken(code);

        GoogleCalendarVinculoRequest vinculo = new GoogleCalendarVinculoRequest();
        vinculo.setCalendarId("primary");
        vinculo.setRefreshToken(refreshToken);
        vinculo.setAtivo(true);

        estabelecimentoService.vincularGoogleCalendar(state, vinculo);
        log.info("Estabelecimento {} vinculado ao Google Calendar com sucesso", state);
    }

    private String trocarCodigoPorRefreshToken(String code) {
        String redirectUri = properties.getRedirectUri();
        if (isBlank(properties.getClientId()) || isBlank(properties.getClientSecret())) {
            throw new IntegrationException("Google Calendar nao configurado: clientId/clientSecret ausentes");
        }
        if (isBlank(redirectUri)) {
            throw new IntegrationException("Google Calendar nao configurado: redirectUri ausente");
        }

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "authorization_code");
        body.add("code", code);
        body.add("client_id", properties.getClientId());
        body.add("client_secret", properties.getClientSecret());
        body.add("redirect_uri", redirectUri);

        try {
            JsonNode response = webClient.post()
                    .uri(properties.getTokenUri())
                    .contentType(org.springframework.http.MediaType.APPLICATION_FORM_URLENCODED)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();

            String refreshToken = response == null ? null : response.path("refresh_token").asText(null);
            if (isBlank(refreshToken)) {
                throw new IntegrationException("Google nao retornou refresh_token. Verifique se usou prompt=consent");
            }
            return refreshToken;
        } catch (WebClientResponseException ex) {
            log.error("Falha ao trocar codigo por token. status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IntegrationException("Falha ao autenticar com Google (verifique credenciais): " + ex.getStatusCode());
        } catch (Exception ex) {
            log.error("Falha inesperada ao trocar codigo por token", ex);
            throw new IntegrationException("Falha ao autenticar com Google", ex);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}


