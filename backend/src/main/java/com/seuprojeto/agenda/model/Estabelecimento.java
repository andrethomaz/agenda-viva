package com.seuprojeto.agenda.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.LocalDateTime;

@Document(collection = "estabelecimentos")
@Data
public class Estabelecimento {
    @Id
    private String id;
    @Indexed
    private String nome;
    private String tipoServico;
    private String timezone;
    private boolean ativo = true;
    private String linkWhatsappAtendente;
    private String linkTelegramAtendente;
    private String linkInstagramAtendente;
    private String linkFacebookAtendente;
    private boolean googleCalendarSyncAtivo = false;
    private String googleCalendarId;
    @JsonIgnore
    private String googleRefreshToken;
    private LocalDateTime googleCalendarUltimaSyncEm;
}
