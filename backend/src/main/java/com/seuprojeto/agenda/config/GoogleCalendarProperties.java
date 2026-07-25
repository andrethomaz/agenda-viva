package com.seuprojeto.agenda.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "agenda-viva.google-calendar")
public class GoogleCalendarProperties {
    private boolean enabled = false;
    private boolean failOnError = false;
    private String tokenUri = "https://oauth2.googleapis.com/token";
    private String apiBaseUrl = "https://www.googleapis.com";
    private String clientId;
    private String clientSecret;
    private String redirectUri;
    private boolean pollingEnabled = true;
    private int pollingIntervalMs = 60000;
}

