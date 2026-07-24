package com.seuprojeto.agenda.dto;

import lombok.Data;

@Data
public class GoogleOAuthCallbackResponse {
    private String estabelecimentoId;
    private boolean sucesso;
    private String mensagem;
}

