package com.seuprojeto.agenda.dto;

import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class ContatosAtendimentoRequest {
    @Pattern(regexp = "^$|^https://wa\\.me/[1-9][0-9]{7,14}$",
        message = "Use https://wa.me/ seguido do numero internacional sem sinais")
    private String linkWhatsappAtendente;

    @Pattern(regexp = "^$|^https://t\\.me/[A-Za-z0-9_]{5,32}$",
        message = "Use https://t.me/ seguido do nome de usuario publico")
    private String linkTelegramAtendente;

    @Pattern(regexp = "^$|^https://ig\\.me/m/[A-Za-z0-9._]{1,30}$",
        message = "Use https://ig.me/m/ seguido do nome de usuario do Instagram")
    private String linkInstagramAtendente;

    @Pattern(regexp = "^$|^https://m\\.me/[A-Za-z0-9.]{1,50}$",
        message = "Use https://m.me/ seguido do nome de usuario da pagina do Facebook")
    private String linkFacebookAtendente;
}
