package com.seuprojeto.agenda.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class GoogleCalendarVinculoRequest {
    @NotBlank
    private String calendarId;

    @NotBlank
    private String refreshToken;

    private boolean ativo = true;
}

