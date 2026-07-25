package com.seuprojeto.agenda.scheduler;

import com.seuprojeto.agenda.service.GoogleCalendarPollingService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(
        prefix = "agenda-viva.google-calendar",
        name = "polling-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class GoogleCalendarPollingScheduler {

    private final GoogleCalendarPollingService pollingService;

    public GoogleCalendarPollingScheduler(GoogleCalendarPollingService pollingService) {
        this.pollingService = pollingService;
    }

    @Scheduled(fixedDelayString = "${agenda-viva.google-calendar.polling-interval-ms:60000}")
    public void executar() {
        try {
            pollingService.executarPolling();
        } catch (Exception ex) {
            log.error("Erro inesperado no scheduler de polling Google Calendar", ex);
        }
    }
}

