# GUIA RÁPIDO - Integração Google Calendar com OAuth

## Para o Backend (já implementado)

Suas variáveis de ambiente devem incluir:

```bash
GOOGLE_CALENDAR_ENABLED=true
GOOGLE_CALENDAR_FAIL_ON_ERROR=false
GOOGLE_CALENDAR_CLIENT_ID=SEU_CLIENT_ID.apps.googleusercontent.com
GOOGLE_CALENDAR_CLIENT_SECRET=SEU_CLIENT_SECRET
GOOGLE_CALENDAR_REDIRECT_URI=https://seu-dominio.com/api/google/oauth/callback
```

## Para o Frontend (implementação sugerida)

### 1) Botão "Conectar Google Calendar"

```html
<button onclick="vincularGoogleCalendar()">
  Conectar Google Calendar
</button>
```

### 2) Função para obter URL e redirecionar

```javascript
async function vincularGoogleCalendar() {
  const estabelecimentoId = "ID_DO_ESTABELECIMENTO"; // do seu context/store
  
  try {
    const response = await fetch(
      `https://sua-api.com/api/google/oauth/authorize?estabelecimentoId=${estabelecimentoId}`
    );
    const data = await response.json();
    
    // Redireciona para o Google para o usuário autorizar
    window.location.href = data.authorizationUrl;
  } catch (error) {
    console.error("Erro ao iniciar autorizacao:", error);
    alert("Falha ao conectar Google Calendar");
  }
}
```

### 3) Após o usuário autorizar no Google

O Google vai redirecionar para:
```
https://seu-dominio.com/api/google/oauth/callback?code=XXXXXX&state=ESTABELECIMENTO_ID
```

O backend processa automaticamente o callback e:
- Troca o `code` por `refresh_token`
- Salva no estabelecimento
- O agendamento passa a sincronizar com Google Calendar

### 4) Confirmar vinculo (opcional)

```javascript
async function confirmarVinculo() {
  const estabelecimentoId = "ID_DO_ESTABELECIMENTO";
  
  const response = await fetch(
    `https://sua-api.com/api/estabelecimentos/${estabelecimentoId}`
  );
  const estab = await response.json();
  
  if (estab.googleCalendarSyncAtivo) {
    console.log("✅ Google Calendar vinculado!");
  } else {
    console.log("❌ Google Calendar não está vinculado");
  }
}
```

## Fluxo Completo (Visual)

```
[Frontend]                    [Backend]                 [Google]
   |                             |                         |
   ├─ Clica "Conectar" ─────────>|                         |
   |                             |                         |
   |<─ Retorna URL ──────────────┤                         |
   |                             |                         |
   ├──────────────────────────────────── Redireciona ────>|
   |                             |                         |
   |                    [Usuário autoriza no Google]       |
   |                             |<──── Retorna code ──────┤
   |<─────── Redireciona ────────────────────────────────>|
   |                             |                         |
   |                             ├─ POST /token ─────────>|
   |                             |<─ access_token, refresh_token
   |                             |                         |
   |                             ├─ Salva no BD ─────────>| (MongoDB)
   |                             |                         |
   |<─ Página de sucesso ────────┤                         |
   |                             |                         |
   ✅ Pronto - Agendamentos      |                         |
      sincronizam!               |                         |
```

## Troubleshooting

### Google não retorna refresh_token

Se o `refresh_token` vier nulo, significa que o usuário já consentiu antes.

**Solução**: Use a barra "Conectar" e o Google vai insistir em `prompt=consent`.

### Agendamentos não sincronizam

Verifique:
1. `GOOGLE_CALENDAR_ENABLED=true`
2. Estabelecimento tem `googleCalendarSyncAtivo=true`
3. Logs de erro na sincronização
4. Calendário do Google é realmente `primary` ou está correto no BD

### Erro 401 Unauthorized na sincronização

`refresh_token` expirou ou inválido.

**Solução**: Desvincula e reconecta o Google Calendar.

## Endpoints Backend

- `GET /api/google/oauth/authorize?estabelecimentoId=XXX` - Gera URL de consentimento
- `GET /api/google/oauth/callback?code=XXX&state=YYY` - Processa callback (automático)
- `PUT /api/estabelecimentos/{id}/google-calendar` - Vincular manualmente (se necessário)
- `DELETE /api/estabelecimentos/{id}/google-calendar` - Desvincular

Pronto! Agora cada estabelecimento pode sincronizar seus agendamentos com Google Calendar em 2 cliques. 🎉

✅ O que foi criado
Novo fluxo OAuth2 automático:
GoogleOAuthService — Gerencia autorização
Generates URL de consentimento com state=estabelecimentoId
Troca code por refresh_token
Salva vínculo automaticamente
GoogleOAuthController — 2 endpoints
GET /api/google/oauth/authorize?estabelecimentoId=X
→ Retorna URL para redirecionar o usuário
GET /api/google/oauth/callback?code=...&state=...
→ Processa automaticamente e salva vínculo
DTOs para respostas
GoogleOAuthAuthorizeResponse — URL de consentimento
GoogleOAuthCallbackResponse — Status do vínculo
Propriedades de config atualizadas
GOOGLE_CALENDAR_REDIRECT_URI — URL do seu domínio/callback
Testes unitários para validar geração de URL e erros
Documentação prática
README.md — Setup completo
GOOGLE_CALENDAR_OAUTH_GUIDE.md — Guia frontend + troubleshooting

📋 Fluxo simplificado (usuário final)
1. Clica "Conectar Google Calendar"
   ↓
2. Backend retorna URL de consentimento
   ↓
3. Usuário autentica no Google
   ↓
4. Google redireciona com code
   ↓
5. Backend salva refresh_token
   ↓
6. ✅ Agendamentos sincronizam automaticamente

🔧 Próximas sugestões
Já funcional, mas opcionais:
Criptografia do refreshToken em repouso (adicionar JPA encryption listener)
UI no painel para "Desconectar Google Calendar" com DELETE /api/estabelecimentos/{id}/google-calendar
Retry automático com backoff se sincronização falhar
Webhook bidirecional: se cliente editar evento no Google, atualizar agendamento aqui
Para sua infraestrutura:
# Lembre de configurar antes de deploy:
GOOGLE_CALENDAR_ENABLED=true
GOOGLE_CALENDAR_CLIENT_ID=seu-client-id.apps.googleusercontent.com
GOOGLE_CALENDAR_CLIENT_SECRET=seu-client-secret
GOOGLE_CALENDAR_REDIRECT_URI=https://seu-dominio.com/api/google/oauth/callback
Pronto! 🎉 Agora é só o frontend chamar /api/google/oauth/authorize?estabelecimentoId=... e o resto funciona automaticamente.

mas esse GOOGLE_CALENDAR_CLIENT_ID=seu-client-id.apps.googleusercontent.com e
GOOGLE_CALENDAR_CLIENT_SECRET=seu-client-secret é da minha aplicação ou do estabelecimento que é meu cliente da aplicação?

Ótima pergunta — é da SUA aplicação, não do estabelecimento.
Pense assim:
CLIENT_ID e CLIENT_SECRET = credenciais da sua plataforma Agenda Viva registrada no Google Cloud
REFRESH_TOKEN = credencial do estabelecimento (cada um tem a sua)
Analogia
É como um aplicativo de delivery:
O app (sua plataforma) se registra no Google → CLIENT_ID + CLIENT_SECRET
Cada restaurante (estabelecimento) autoriza sua conta Google → ganha um REFRESH_TOKEN único

Fluxo técnico real
┌─────────────────────────────────────────────────────────────────┐
│                      Google Cloud Console                       │
│  (você faz isso UMA VEZ para sua plataforma)                    │
│                                                                 │
│  1. Criar projeto                                              │
│  2. Ativar Google Calendar API                                 │
│  3. Criar OAuth 2.0 "Web Application"                          │
│  4. Gerar CLIENT_ID + CLIENT_SECRET                            │
│  5. Redirect URIs: https://seu-dominio.com/api/google/oauth/.. │
└─────────────────────────────────────────────────────────────────┘
↓
(você salva em .env)
GOOGLE_CALENDAR_CLIENT_ID=xxx.apps.googleusercontent.com
GOOGLE_CALENDAR_CLIENT_SECRET=xxx
GOOGLE_CALENDAR_REDIRECT_URI=https://seu-dominio.com/api/google/oauth/callback

┌─────────────────────────────────────────────────────────────────┐
│          Estabelecimento (seu cliente) clica no painel         │
│        "Conectar meu Google Calendar à minha agenda"            │
│                                                                 │
│  ① Backend usa CLIENT_ID/SECRET para gerar URL de consentimento │
│  ② Redireciona para: accounts.google.com/o/oauth2/v2/auth?...  │
│  ③ Estabelecimento **autentica com a CONTA DELE do Google**    │
│  ④ Concede permissão ao **seu app** (Agenda Viva)              │
│  ⑤ Google retorna AUTHORIZATION_CODE                           │
│  ⑥ Backend troca CODE por REFRESH_TOKEN                        │
│  ⑦ Salva REFRESH_TOKEN no banco (BD → Estabelecimento)         │
└─────────────────────────────────────────────────────────────────┘
↓
Agora cada estabelecimento tem:
- refresh_token_dele (único, sensível)
- calendarId_dele (ex: primary)
- googleCalendarSyncAtivo = true

No seu pom.xml / .env / configuração
# === SUA PLATAFORMA (uma vez) ===
GOOGLE_CALENDAR_ENABLED=true
GOOGLE_CALENDAR_CLIENT_ID=1234567890-abcdefg.apps.googleusercontent.com
GOOGLE_CALENDAR_CLIENT_SECRET=GOCSPX-_abcd1234efgh5678
GOOGLE_CALENDAR_REDIRECT_URI=https://seu-dominio.com/api/google/oauth/callback

# === CADA ESTABELECIMENTO (dinamicamente via OAuth) ===
# Não precisa de .env, fica salvo no MongoDB:
# Estabelecimento.googleRefreshToken = "1//0g..." (único dele)
# Estabelecimento.googleCalendarId = "primary" (dele)
# Estabelecimento.googleCalendarSyncAtivo = true

Resumo: quem precisa de quê
Item
Quem tem
Como fica
CLIENT_ID
VOCÊ (plataforma)
.env / variável de ambiente
CLIENT_SECRET
VOCÊ (plataforma)
.env / variável de ambiente
REDIRECT_URI
VOCÊ (plataforma)
.env / seu domínio
REFRESH_TOKEN
Estabelecimento
Banco de dados (após autorizar)
CALENDAR_ID
Estabelecimento
Banco de dados (após autorizar)

Onde você consegue CLIENT_ID e CLIENT_SECRET
Acesse Google Cloud Console: https://console.cloud.google.com
Crie um novo projeto (ou use um existente)
Ative Google Calendar API
Vá para Credenciais → Criar credencial → OAuth 2.0 (Web Application)
Configure:
Authorized JavaScript origins: https://seu-dominio.com
Authorized redirect URIs: https://seu-dominio.com/api/google/oauth/callback
Copie Client ID e Client Secret para seu .env
Pronto! Agora seus estabelecimentos conseguem autorizar sem você compartilhar nada sensível com eles. 🔐