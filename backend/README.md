# Agenda Viva Backend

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

