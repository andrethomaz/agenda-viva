package com.seuprojeto.agenda.integration.whatsapp;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seuprojeto.agenda.exception.IntegrationException;
import com.seuprojeto.agenda.model.WhatsAppCanal;
import com.seuprojeto.agenda.util.PhoneUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class TwilioWhatsAppClient {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    public TwilioWhatsAppClient(WebClient webClient, ObjectMapper objectMapper) {
        this.webClient = webClient;
        this.objectMapper = objectMapper;
    }

    public void enviarTexto(WhatsAppCanal canal, String destino, String texto) {
        String accountSid = normalizeCredential(canal.getAccountSid());
        String authToken = normalizeCredential(canal.getAuthToken());
        if (accountSid == null || authToken == null) {
            throw new IntegrationException("Credenciais Twilio ausentes ou invalidas no canal WhatsApp");
        }

        log.info("Enviando WhatsApp via Twilio. accountSid={}, fromNumber={}, authTokenLen={}",
            mask(accountSid), canal.getFromNumber(), authToken.length());

        String url = "https://api.twilio.com/2010-04-01/Accounts/" + accountSid + "/Messages.json";
        String to = normalizeDestino(destino);
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("To", to);
        body.add("From", canal.getFromNumber());
        body.add("Body", texto);

        try {
            webClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .headers(headers -> headers.setBasicAuth(accountSid, authToken))
                    .bodyValue(body)
                    .retrieve()
                    .toBodilessEntity()
                    .block();
        } catch (WebClientResponseException ex) {
            log.error("Falha Twilio API ao enviar WhatsApp. accountSid={} status={} body={}", mask(accountSid), ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IntegrationException("Falha ao enviar mensagem para Twilio API: " + ex.getStatusCode());
        } catch (Exception ex) {
            log.error("Falha inesperada ao enviar WhatsApp para destino {}", destino, ex);
            throw new IntegrationException("Falha ao enviar mensagem para Twilio API");
        }
    }

    public void enviarListPicker(WhatsAppCanal canal, String destino, String corpo,
                                 String tituloBotao, List<WhatsAppListItem> itens) {
        String contentSid = normalizeCredential(canal.getInteractiveListContentSid());
        if (contentSid == null) {
            throw new IntegrationException("Content SID do list picker ausente no canal WhatsApp");
        }
        if (itens == null || itens.isEmpty() || itens.size() > 10) {
            throw new IntegrationException("List picker deve possuir entre 1 e 10 itens");
        }

        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("1", limitar(corpo, 1024));
        variables.put("2", limitar(tituloBotao, 20));
        for (int i = 0; i < itens.size(); i++) {
            WhatsAppListItem item = itens.get(i);
            int base = 3 + i * 3;
            variables.put(String.valueOf(base), limitar(item.title(), 24));
            variables.put(String.valueOf(base + 1), limitar(item.description(), 72));
            variables.put(String.valueOf(base + 2), limitar(item.id(), 200));
        }

        enviarContent(canal, destino, contentSid, variables);
    }

    private void enviarContent(WhatsAppCanal canal, String destino, String contentSid,
                               Map<String, String> variables) {
        String accountSid = normalizeCredential(canal.getAccountSid());
        String authToken = normalizeCredential(canal.getAuthToken());
        if (accountSid == null || authToken == null) {
            throw new IntegrationException("Credenciais Twilio ausentes ou invalidas no canal WhatsApp");
        }
        String variablesJson;
        try {
            variablesJson = objectMapper.writeValueAsString(variables);
        } catch (JsonProcessingException ex) {
            throw new IntegrationException("Nao foi possivel montar o list picker WhatsApp");
        }
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("To", normalizeDestino(destino));
        body.add("From", canal.getFromNumber());
        body.add("ContentSid", contentSid);
        body.add("ContentVariables", variablesJson);
        enviarFormulario(accountSid, authToken, body);
    }

    private void enviarFormulario(String accountSid, String authToken, MultiValueMap<String, String> body) {
        String url = "https://api.twilio.com/2010-04-01/Accounts/" + accountSid + "/Messages.json";
        try {
            webClient.post().uri(url).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .headers(headers -> headers.setBasicAuth(accountSid, authToken))
                .bodyValue(body).retrieve().toBodilessEntity().block();
        } catch (WebClientResponseException ex) {
            log.error("Falha Twilio API ao enviar mensagem interativa. accountSid={} status={} body={}",
                mask(accountSid), ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new IntegrationException("Falha ao enviar mensagem interativa para Twilio API: " + ex.getStatusCode());
        } catch (Exception ex) {
            throw new IntegrationException("Falha ao enviar mensagem interativa para Twilio API");
        }
    }

    private String limitar(String valor, int maximo) {
        if (valor == null) {
            return "";
        }
        return valor.length() <= maximo ? valor : valor.substring(0, maximo);
    }

    private String normalizeDestino(String destino) {
        if (destino == null) {
            throw new IntegrationException("Numero de destino invalido");
        }
        if (destino.startsWith("whatsapp:")) {
            return destino;
        }
        String normalized = PhoneUtil.normalize(destino);
        if (normalized.isBlank()) {
            throw new IntegrationException("Numero de destino invalido");
        }
        return "whatsapp:+" + normalized;
    }

    private String normalizeCredential(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isBlank() ? null : trimmed;
    }

    private String mask(String value) {
        if (value == null || value.length() < 8) {
            return "***";
        }
        return value.substring(0, 4) + "***" + value.substring(value.length() - 4);
    }
}
