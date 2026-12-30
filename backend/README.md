# Agenda Viva Backend

## Atendimento humano por WhatsApp, Telegram, Instagram ou Facebook Messenger

Cadastre os links opcionais de cada estabelecimento com `PUT /api/estabelecimentos/{id}/contatos-atendimento`:

```json
{
  "linkWhatsappAtendente": "https://wa.me/5511999999999",
  "linkTelegramAtendente": "https://t.me/atendente_exemplo",
  "linkInstagramAtendente": "https://ig.me/m/atendente.exemplo",
  "linkFacebookAtendente": "https://m.me/pagina.exemplo"
}
```

Os links sao opcionais e validados por plataforma: WhatsApp recebe numero internacional somente com digitos em `wa.me`; Telegram recebe usuario publico em `t.me`; Instagram recebe usuario em `ig.me/m/`; Facebook Messenger recebe usuario da pagina em `m.me/`. O endpoint substitui os quatro contatos: envie `null`, string vazia ou omita um campo para remove-lo. O `PUT /api/estabelecimentos/{id}` normal nao altera esses links. Consulte-os no `GET /api/estabelecimentos/{id}`. Disponibilidade dos links Instagram/Facebook depende de a conta ou pagina aceitar mensagens diretas.

Ao escolher `0`, o cliente recebe somente os links configurados; caso nao haja contatos, recebe um aviso. O atendimento ocorre em outra conversa e as mensagens enviadas ao bot nao sao encaminhadas ao atendente. Nesta conversa, `1` retoma o fluxo e `2` encerra. Apos 5 minutos sem interacao com o bot, a proxima mensagem inicia novo atendimento. A Twilio continua sendo usada pelo numero do bot.

### Menus interativos (list picker)

Os menus de serviços, profissionais, horários e agendamentos podem ser enviados como list picker da Twilio. A ativação é opcional por canal:

```json
{
  "estabelecimentoId": "ID_DO_ESTABELECIMENTO",
  "fromNumber": "whatsapp:+5511999999999",
  "accountSid": "AC...",
  "authToken": "...",
  "authSigningKey": "...",
  "ativo": true,
  "interactiveMenusAtivos": true,
  "interactiveListContentSid": "HX..."
}
```

`interactiveListContentSid` deve ser o Content SID de um template `twilio/list-picker` criado no Twilio Content Template Builder, com variáveis para corpo, botão e até 10 itens. O backend usa os IDs `1` a `10` como seleção para manter o fluxo atual; a resposta interativa também é lida pelos campos `ListId`/`ButtonPayload` quando o provedor os enviar. Se a flag estiver falsa, o Content SID estiver ausente ou houver mais de 10 opções, o sistema usa a mensagem textual existente.

O list picker exige o suporte do canal e as regras da sessão do WhatsApp. Teste primeiro em um número de homologação; fora da janela de atendimento, aplicam-se as regras de templates do provedor.

## Integracao com Google Calendar

Esta implementacao adiciona sincronizacao unidirecional dos agendamentos do sistema para o Google Calendar do estabelecimento.

### O que foi adicionado

- Vinculo de Google Calendar por estabelecimento
- Sincronizacao automatica em criacao/atualizacao/reagendamento de agendamento
- Remocao do evento no Google Calendar em cancelamento/remocao de agendamento
- Armazenamento do `googleCalendarEventId` no `Agendamento`

### Variaveis de ambiente

```bash
GOOGLE_CALENDAR_ENABLED=true
GOOGLE_CALENDAR_FAIL_ON_ERROR=false
GOOGLE_CALENDAR_CLIENT_ID=seu-client-id.apps.googleusercontent.com
GOOGLE_CALENDAR_CLIENT_SECRET=seu-client-secret
GOOGLE_CALENDAR_REDIRECT_URI=https://sua-api.com/api/google/oauth/callback
```

### Preparacao no Google Cloud (uma vez para sua plataforma)

1. Criar projeto no Google Cloud Console
2. Habilitar API "Google Calendar API"
3. Criar credencial OAuth 2.0 do tipo "Web Application"
4. Adicionar no campo "Authorized redirect URIs": `https://sua-api.com/api/google/oauth/callback`
5. Copiar `client_id` e `client_secret` para variáveis de ambiente

### Fluxo de autorizacao por estabelecimento (Frontend)

#### 1) Obter URL de autorizacao
```bash
GET /api/google/oauth/authorize?estabelecimentoId=ID_DO_ESTABELECIMENTO
```

Resposta:
```json
{
  "authorizationUrl": "https://accounts.google.com/o/oauth2/v2/auth?..."
}
```

Redirecione o proprietário do estabelecimento para esse URL.

#### 2) Google retorna código no callback
Google redireciona para: `https://sua-api.com/api/google/oauth/callback?code=...&state=...`

O backend processa automaticamente e salva o vínculo.

#### 3) Confirmar vinculo (opcional)
```bash
GET /api/estabelecimentos/{id}
```

Deve retornar `googleCalendarSyncAtivo: true` e `googleCalendarId` preenchido.

### Endpoints manuais de vinculo (se necessário)

- `PUT /api/estabelecimentos/{id}/google-calendar` - Vincular manualmente
- `DELETE /api/estabelecimentos/{id}/google-calendar` - Desvincular

Payload de vinculo manual:

```json
{
  "calendarId": "primary",
  "refreshToken": "1//0g...",
  "ativo": true
}
```

### Observacoes importantes

- Google pode não enviar `refresh_token` se já houve consentimento anterior sem `prompt=consent`.
- Cada estabelecimento autoriza com **a conta Google dele** (não a sua).
- Se o dono quiser usar agenda específica, salve `calendarId` diferente de `primary`.
- Guardar `refreshToken` com segurança (ideal: criptografado em repouso).
- Quando `GOOGLE_CALENDAR_ENABLED=false`, sincronizacao é desativada.
- Com `GOOGLE_CALENDAR_FAIL_ON_ERROR=false`, falhas de integracao nao bloqueiam agendamento local.

