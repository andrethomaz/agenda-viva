package com.seuprojeto.agenda.controller;

import com.seuprojeto.agenda.dto.GoogleOAuthAuthorizeResponse;
import com.seuprojeto.agenda.dto.GoogleOAuthCallbackResponse;
import com.seuprojeto.agenda.service.GoogleOAuthService;
import jakarta.validation.constraints.NotBlank;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/api/google/oauth")
public class GoogleOAuthController {

    private final GoogleOAuthService googleOAuthService;

    public GoogleOAuthController(GoogleOAuthService googleOAuthService) {
        this.googleOAuthService = googleOAuthService;
    }

    @GetMapping("/authorize")
    public ResponseEntity<GoogleOAuthAuthorizeResponse> authorize(@RequestParam @NotBlank String estabelecimentoId) {
        String authUrl = googleOAuthService.gerarUrlAutorizacao(estabelecimentoId);
        GoogleOAuthAuthorizeResponse response = new GoogleOAuthAuthorizeResponse();
        response.setAuthorizationUrl(authUrl);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/callback")
    public ResponseEntity<GoogleOAuthCallbackResponse> callback(@RequestParam String code,
                                                               @RequestParam String state,
                                                               @RequestParam(required = false) String error) {
        GoogleOAuthCallbackResponse response = new GoogleOAuthCallbackResponse();

        if (error != null) {
            log.warn("Erro no callback OAuth do Google: {}", error);
            response.setSucesso(false);
            response.setMensagem("Autorizacao recusada: " + error);
            return ResponseEntity.badRequest().body(response);
        }

        try {
            googleOAuthService.processarCallback(code, state);
            response.setEstabelecimentoId(state);
            response.setSucesso(true);
            response.setMensagem("Google Calendar vinculado com sucesso");
            return ResponseEntity.ok(response);
        } catch (Exception ex) {
            log.error("Erro ao processar callback OAuth", ex);
            response.setEstabelecimentoId(state);
            response.setSucesso(false);
            response.setMensagem("Falha ao vincular Google Calendar: " + ex.getMessage());
            return ResponseEntity.badRequest().body(response);
        }
    }
}

