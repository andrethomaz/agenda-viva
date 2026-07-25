package com.seuprojeto.agenda.integration.googlecalendar;

import com.fasterxml.jackson.databind.JsonNode;
import com.seuprojeto.agenda.config.GoogleCalendarProperties;
import com.seuprojeto.agenda.exception.IntegrationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class GoogleCalendarClient {

    private final WebClient webClient;
    private final GoogleCalendarProperties properties;

    public GoogleCalendarClient(WebClient webClient, GoogleCalendarProperties properties) {
        this.webClient = webClient;
        this.properties = properties;
    }

    public String criarEvento(String accessToken,
                              String calendarId,
                              String resumo,
                              String descricao,
                              String inicioIso,
                              String fimIso,
                              String timezone) {
        String path = "/calendar/v3/calendars/" + encode(calendarId) + "/events";
        Map<String, Object> body = montarBodyEvento(resumo, descricao, inicioIso, fimIso, timezone);

        try {
            JsonNode response = webClient.post()
                    .uri(properties.getApiBaseUrl() + path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> h.setBearerAuth(accessToken))
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block();

            String eventId = response == null ? null : response.path("id").asText(null);
            if (eventId == null || eventId.isBlank()) {
                throw new IntegrationException("Google Calendar nao retornou id do evento");
            }
            return eventId;
        } catch (WebClientResponseException ex) {
            log.error("Falha ao criar evento no Google Calendar. status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IntegrationException("Falha ao criar evento no Google Calendar: " + ex.getStatusCode());
        }
    }

    public void atualizarEvento(String accessToken,
                                String calendarId,
                                String eventId,
                                String resumo,
                                String descricao,
                                String inicioIso,
                                String fimIso,
                                String timezone) {
        String path = "/calendar/v3/calendars/" + encode(calendarId) + "/events/" + encode(eventId);
        Map<String, Object> body = montarBodyEvento(resumo, descricao, inicioIso, fimIso, timezone);

        try {
            webClient.patch()
                    .uri(properties.getApiBaseUrl() + path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> h.setBearerAuth(accessToken))
                    .bodyValue(body)
                    .retrieve()
                    .toBodilessEntity()
                    .block();
        } catch (WebClientResponseException ex) {
            log.error("Falha ao atualizar evento no Google Calendar. status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IntegrationException("Falha ao atualizar evento no Google Calendar: " + ex.getStatusCode());
        }
    }

    public void removerEvento(String accessToken, String calendarId, String eventId) {
        String path = "/calendar/v3/calendars/" + encode(calendarId) + "/events/" + encode(eventId);

        try {
            webClient.delete()
                    .uri(properties.getApiBaseUrl() + path)
                    .headers(h -> h.setBearerAuth(accessToken))
                    .retrieve()
                    .toBodilessEntity()
                    .block();
        } catch (WebClientResponseException.NotFound ex) {
            log.warn("Evento Google Calendar ja nao existe. calendarId={} eventId={}", calendarId, eventId);
        } catch (WebClientResponseException ex) {
            log.error("Falha ao remover evento no Google Calendar. status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IntegrationException("Falha ao remover evento no Google Calendar: " + ex.getStatusCode());
        }
    }

    private Map<String, Object> montarBodyEvento(String resumo, String descricao, String inicioIso, String fimIso, String timezone) {
        return Map.of(
                "summary", resumo,
                "description", descricao,
                "start", Map.of("dateTime", inicioIso, "timeZone", timezone),
                "end", Map.of("dateTime", fimIso, "timeZone", timezone)
        );
    }

    /**
     * Lista eventos atualizados desde updatedMinIso (formato RFC3339).
     * Inclui eventos cancelados (showDeleted=true) para detectar exclusões.
     */
    public List<JsonNode> listEventosAtualizados(String accessToken, String calendarId, String updatedMinIso) {
        String base = properties.getApiBaseUrl() + "/calendar/v3/calendars/" + encode(calendarId) + "/events";
        List<JsonNode> todos = new ArrayList<>();
        String pageToken = null;

        try {
            do {
                UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromHttpUrl(base)
                        .queryParam("updatedMin", updatedMinIso)
                        .queryParam("showDeleted", "true")
                        .queryParam("singleEvents", "true")
                        .queryParam("maxResults", "250");
                if (pageToken != null) {
                    uriBuilder.queryParam("pageToken", pageToken);
                }

                JsonNode response = webClient.get()
                        .uri(uriBuilder.toUriString())
                        .headers(h -> h.setBearerAuth(accessToken))
                        .retrieve()
                        .bodyToMono(JsonNode.class)
                        .block();

                if (response == null) break;

                JsonNode items = response.path("items");
                if (items.isArray()) {
                    items.forEach(todos::add);
                }

                JsonNode nextToken = response.path("nextPageToken");
                pageToken = nextToken.isMissingNode() ? null : nextToken.asText(null);
            } while (pageToken != null);

        } catch (WebClientResponseException ex) {
            log.error("Falha ao listar eventos Google Calendar. status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IntegrationException("Falha ao listar eventos Google Calendar: " + ex.getStatusCode());
        }

        return todos;
    }

    private String encode(String segment) {
        return UriUtils.encodePathSegment(segment, StandardCharsets.UTF_8);
    }
}

