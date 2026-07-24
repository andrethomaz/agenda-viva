package com.seuprojeto.agenda.integration.googlecalendar;

import com.fasterxml.jackson.databind.JsonNode;
import com.seuprojeto.agenda.config.GoogleCalendarProperties;
import com.seuprojeto.agenda.exception.IntegrationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Slf4j
@Component
public class GoogleCalendarAuthClient {

    private final WebClient webClient;
    private final GoogleCalendarProperties properties;

    public GoogleCalendarAuthClient(WebClient webClient, GoogleCalendarProperties properties) {
        this.webClient = webClient;
        this.properties = properties;
    }

    public String obterAccessToken(String refreshToken) {
        if (isBlank(properties.getClientId()) || isBlank(properties.getClientSecret())) {
            throw new IntegrationException("Google Calendar nao configurado: clientId/clientSecret ausentes");
        }
        if (isBlank(refreshToken)) {
            throw new IntegrationException("Google Calendar nao configurado: refresh token ausente");
        }

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "refresh_token");
        body.add("client_id", properties.getClientId());
        body.add("client_secret", properties.getClientSecret());
        body.add("refresh_token", refreshToken);

        try {
            JsonNode response = webClient.post()
                    .uri(properties.getTokenUri())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();

            String accessToken = response == null ? null : response.path("access_token").asText(null);
            if (isBlank(accessToken)) {
                throw new IntegrationException("Resposta invalida ao obter token do Google Calendar");
            }
            return accessToken;
        } catch (WebClientResponseException ex) {
            log.error("Falha OAuth Google. status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IntegrationException("Falha ao autenticar com Google Calendar: " + ex.getStatusCode());
        } catch (Exception ex) {
            throw new IntegrationException("Falha ao autenticar com Google Calendar", ex);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

