# 📡 Contrato de API & MCP — PolicyPilot AI

> Este documento define o contrato oficial entre **Backend** e **Frontend** (e clientes **MCP**). Qualquer alteração em rotas, DTOs, status HTTP ou tools MCP durante o desenvolvimento deve ser refletida aqui antes do merge do PR.

- **Base URL REST:** `/api/v1`
- **Autenticação:** `Authorization: Bearer <JWT_KEYCLOAK>` (exceto `/actuator/health`, `/swagger-ui/**`, `/v3/api-docs/**` e `/mcp` conforme configuração definida na Entrega #11).
- **Formato de Erro Padrão:** **RFC 7807 (`application/problem+json`)**

```json
{
  "type": "https://policypilot.dev/errors/validation-error",
  "title": "Validation Failed",
  "status": 400,
  "detail": "Field 'department' must be one of: RH, TI, FINANCEIRO, GERAL",
  "instance": "/api/v1/documents",
  "timestamp": "2026-12-03T14:00:00Z",
  "errors": {
    "department": "Invalid department code"
  }
}
```

### Catálogo de `type` de erro *(implementado na Entrega #1 — `GlobalExceptionHandler`)*

Todas as respostas de erro incluem `type`, `title`, `status`, `detail`, `instance` (path da requisição) e `timestamp` (ISO-8601 UTC). O campo `errors` (mapa `campo → mensagem`) aparece apenas em erros de validação. Erros `5xx` **nunca** expõem mensagens internas ou stack traces.

| HTTP | `type` | `title` | Origem |
|---|---|---|---|
| `400` | `https://policypilot.dev/errors/validation-error` | `Validation Failed` | Bean Validation (`@Valid` body, parâmetros, `ConstraintViolationException`) — inclui `errors` |
| `400` | `https://policypilot.dev/errors/malformed-request` | `Malformed Request` | Body ausente ou JSON inválido |
| `401` | `https://policypilot.dev/errors/unauthorized` | `Unauthorized` | Token ausente (`WWW-Authenticate: Bearer`) ou inválido/expirado (`WWW-Authenticate: Bearer error="invalid_token"`) |
| `403` | `https://policypilot.dev/errors/forbidden` | `Forbidden` | Role insuficiente (ex.: não-admin em `/api/v1/audit/**`) ou acesso cross-department bloqueado (`DepartmentAccessDeniedException`) |
| `404` | `https://policypilot.dev/errors/resource-not-found` | `Resource Not Found` | Recurso de domínio inexistente (`ResourceNotFoundException`) |
| `409` | `https://policypilot.dev/errors/conflict` | `Conflict` | Violação de regra de negócio/estado (`BusinessConflictException`, ex.: transição inválida de chamado) |
| `500` | `https://policypilot.dev/errors/internal-error` | `Internal Server Error` | Erro inesperado (mensagem genérica) |
| `4xx/5xx` | `https://policypilot.dev/errors/<status-slug>` | Padrão do Spring | Demais erros do framework (ex.: `not-found` para rota inexistente, `method-not-allowed`, `unsupported-media-type`) |

### Endpoints Operacionais & Identidade *(Entregas #1, #3 e #4)*

| Método | Rota | Autenticação | Resposta |
|---|---|---|---|
| `GET` | `/actuator/health` | Pública | `200 OK` → `{"status":"UP", ...}` (liveness/readiness probes habilitados; sem detalhes internos) |
| `GET` | `/actuator/info` | `Bearer JWT` | `200 OK` → metadados da aplicação |
| `GET` | `/v3/api-docs` | Pública | `200 OK` → especificação OpenAPI 3 (`BearerAuth` + `KeycloakOAuth2` PKCE) |
| `GET` | `/swagger-ui.html` | Pública | `302 Found` → redireciona para `/swagger-ui/index.html` (`200 OK`) |
| `GET` | `/api/v1/auth/me` | `Bearer JWT` | `200 OK` → identidade resolvida do JWT e departamentos permitidos |

> **CORS (Entrega #4):** origens configuradas via `app.cors.allowed-origins` (`http://localhost:5173` por padrão, `allowCredentials = true`, métodos `GET, POST, PUT, PATCH, DELETE, OPTIONS` e headers expostos `Location`, `WWW-Authenticate`). Origens não autorizadas são rejeitadas (`403 Forbidden`).

#### `GET /api/v1/auth/me`
Retorna a identidade autenticada extraída do token OIDC e os departamentos autorizados (`GERAL` + departamentos derivados das roles; todos os departamentos para `ROLE_ADMIN`).

```json
{
  "userId": "e404b1d8-34e1-4aae-9709-09ec997437ca",
  "email": "ana.rh@policypilot.local",
  "isAdmin": false,
  "roles": [
    "ROLE_DEPT_RH"
  ],
  "allowedDepartments": [
    "GERAL",
    "RH"
  ]
}
```

---

## 1. Documentos & Base de Conhecimento (`/api/v1/documents`)

### `POST /api/v1/documents`
Ingere um arquivo (`PDF` ou `Markdown`) para um departamento autorizado, com deduplicação idempotente por `SHA-256`.

- **Content-Type:** `multipart/form-data`
- **Campos:**
  - `file`: arquivo `.pdf` ou `.md` (máx. `10MB`)
  - `department`: `RH` | `TI` | `FINANCEIRO` | `GERAL`
  - `title` *(opcional)*: título amigável do documento
- **Respostas:**
  - `201 Created` (novo documento ingerido, segmentado e vetorizado no `pgvector` com `status = "INDEXED"` e `chunkCount` preenchido)
  - `200 OK` (documento idêntico já existente pelo `sha256Hash` em departamento autorizado -> `duplicate: true`)
  - `400 Bad Request` (extensão diferente de `.pdf`/`.md`, tamanho > `10MB`, departamento inválido, PDF corrompido ou documento sem texto extraível)
  - `409 Conflict` (conteúdo idêntico já cadastrado em departamento sem permissão de acesso, evitando vazamento de metadados)

```json
{
  "id": "b19d2b2e-7b21-4a7d-9b34-21f7b0a5e911",
  "title": "Política de Férias e Benefícios",
  "fileName": "rh-politica-ferias-beneficios.md",
  "department": "RH",
  "sha256Hash": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "chunkCount": 14,
  "status": "INDEXED",
  "duplicate": false,
  "uploadedBy": "ana.rh@policypilot.local",
  "createdAt": "2026-12-03T14:05:00Z"
}
```

### `GET /api/v1/documents`
Lista documentos visíveis ao usuário autenticado (paginado).
- **Query Params:** `department` (opcional), `page` (default `0`), `size` (default `20`).
- **Resposta `200 OK`:**

```json
{
  "content": [
    {
      "id": "b19d2b2e-7b21-4a7d-9b34-21f7b0a5e911",
      "title": "Política de Férias e Benefícios",
      "fileName": "rh-politica-ferias-beneficios.md",
      "department": "RH",
      "chunkCount": 14,
      "status": "INDEXED",
      "createdAt": "2026-12-03T14:05:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

### `GET /api/v1/documents/{id}`
Retorna os metadados detalhados de um documento autorizado (`200 OK` ou `403`/`404`).

### `DELETE /api/v1/documents/{id}`
Remove o documento do catálogo e todos os seus vetores associados no `pgvector` (`204 No Content`).

---

## 2. Copiloto RAG & Tool Calling (`/api/v1/chat`)

### `POST /api/v1/chat`
Envia uma pergunta ao copiloto. O departamento permitido é extraído **exclusivamente do JWT**.

- **Request:**
```json
{
  "conversationId": "9f8c7b6a-1234-4abc-9def-001122334455",
  "message": "Quantos dias antes preciso solicitar minhas férias e qual o status do chamado PP-1001?"
}
```
*(Se `conversationId` for `null` ou omitido, o backend gera um novo UUID. O campo `toolsExecuted` retorna `[]` até a Entrega #10, quando o Tool Calling de chamados for acoplado ao chat. A busca aplica o limiar `app.rag.similarity-threshold` — padrão `0.68` — e um guardrail contra *prompt injection*; em ambos os casos de bloqueio ou ausência de evidência confiável, `grounded` retorna `false` com `citations: []` e resposta segura de fallback. Se `conversationId` pertencer a outro usuário, retorna `403 Forbidden` em RFC 7807.)*

- **Response `200 OK`:**
```json
{
  "conversationId": "9f8c7b6a-1234-4abc-9def-001122334455",
  "answer": "De acordo com a Política de Férias (RH), a solicitação deve ser feita com pelo menos 30 dias de antecedência. Além disso, consultei o chamado PP-1001 e ele está com status IN_PROGRESS na fila de TI.",
  "grounded": true,
  "citations": [
    {
      "documentId": "b19d2b2e-7b21-4a7d-9b34-21f7b0a5e911",
      "documentName": "rh-politica-ferias-beneficios.md",
      "department": "RH",
      "page": 1,
      "excerpt": "Toda solicitação de férias deve ser registrada no portal com antecedência mínima de 30 dias corridos...",
      "score": 0.89
    }
  ],
  "toolsExecuted": [
    {
      "toolName": "getTicketStatus",
      "summary": "Consultou protocolo PP-1001 (status: IN_PROGRESS)"
    }
  ],
  "latencyMs": 842
}
```

### `GET /api/v1/chat/conversations`
Lista os resumos das conversas pertencentes exclusivamente ao usuário autenticado, ordenados por `updatedAt` decrescente (`200 OK`, `401`).

- **Response `200 OK`:**
```json
[
  {
    "id": "9f8c7b6a-1234-4abc-9def-001122334455",
    "title": "Qual o prazo mínimo para solicitar férias?",
    "messageCount": 4,
    "createdAt": "2026-12-31T17:30:00Z",
    "updatedAt": "2026-12-31T17:31:15Z"
  }
]
```

### `GET /api/v1/chat/conversations/{id}/messages`
Retorna as mensagens persistidas via JDBC Chat Memory (`spring_ai_chat_memory`) em ordem cronológica para uma conversa do usuário autenticado (`200 OK`, `401`, `403 Forbidden` se pertencer a outro usuário, `404 Not Found` se inexistente).

- **Response `200 OK`:**
```json
[
  {
    "role": "USER",
    "content": "Qual o prazo mínimo para solicitar férias?",
    "timestamp": "2026-12-31T17:30:00Z"
  },
  {
    "role": "ASSISTANT",
    "content": "De acordo com a Política de Férias (RH), a solicitação deve ser feita com pelo menos 30 dias de antecedência.",
    "timestamp": "2026-12-31T17:30:01Z"
  }
]
```

---

## 3. Chamados de Suporte (`/api/v1/tickets`)

Estados permitidos: `OPEN` → `IN_PROGRESS` → `RESOLVED` → `CLOSED` (ou `OPEN` → `CLOSED`).

### `GET /api/v1/tickets`
Lista chamados filtrados por permissão (usuário comum vê seus próprios chamados; `ROLE_ADMIN` ou atendente do departamento vê os do escopo).
- **Query Params:** `status`, `department`, `page`, `size`.

### `POST /api/v1/tickets`
Cria um chamado manualmente.
- **Request:**
```json
{
  "title": "Acesso à VPN corporativa",
  "description": "Meu token MFA foi trocado e a VPN retorna erro de autenticação.",
  "department": "TI",
  "priority": "HIGH"
}
```
- **Response `201 Created`:**
```json
{
  "id": 1,
  "protocol": "PP-1001",
  "title": "Acesso à VPN corporativa",
  "description": "Meu token MFA foi trocado e a VPN retorna erro de autenticação.",
  "department": "TI",
  "priority": "HIGH",
  "status": "OPEN",
  "requesterEmail": "ana.rh@policypilot.local",
  "createdByAi": false,
  "createdAt": "2026-12-03T14:20:00Z",
  "updatedAt": "2026-12-03T14:20:00Z"
}
```

### `GET /api/v1/tickets/{id}`
Detalha chamado + lista de comentários (`200 OK`).

### `PATCH /api/v1/tickets/{id}/status`
Atualiza o status validando a máquina de estados (`200 OK` ou `409 Conflict` em transição inválida).
```json
{
  "status": "IN_PROGRESS"
}
```

### `POST /api/v1/tickets/{id}/comments`
Adiciona um comentário ao chamado (`201 Created`).
```json
{
  "body": "Validando o reset de MFA no diretório corporativo."
}
```

---

## 4. Auditoria e Métricas de IA (`/api/v1/audit`)

### `GET /api/v1/audit/ai-usage` *(Apenas `ROLE_ADMIN`)*
Retorna resumo agregado de uso e logs recentes do copiloto (`200 OK`).

```json
{
  "totalQueries": 128,
  "groundedRate": 0.91,
  "fallbackCount": 12,
  "toolCallsCount": 34,
  "averageLatencyMs": 760,
  "recentLogs": [
    {
      "id": "a1b2c3d4-0000-1111-2222-333344445555",
      "userEmail": "ana.rh@policypilot.local",
      "questionPreview": "Quantos dias antes preciso solicitar férias?",
      "grounded": true,
      "toolsExecuted": [],
      "latencyMs": 680,
      "createdAt": "2026-12-03T14:25:00Z"
    }
  ]
}
```

---

## 5. MCP Server (`/mcp`)

Exposto via `spring-ai-starter-mcp-server-webmvc` na Entrega #11.

| MCP Tool Name | Parâmetros | Retorno |
|---|---|---|
| `search_company_policies` | `query` (string), `department` (opcional) | Trechos mais relevantes no `pgvector` com nome do documento e score |
| `get_ticket_status` | `protocol` (string, ex.: `PP-1001`) | Status atual, prioridade, departamento e última atualização |
| `list_my_tickets` | `requesterEmail` (string) | Lista resumida de chamados do colaborador |
| `create_support_ticket` | `title`, `description`, `department`, `priority`, `requesterEmail` | Protocolo gerado (`PP-XXXX`) e confirmação de abertura |
