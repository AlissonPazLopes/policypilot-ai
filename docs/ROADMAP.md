# 🗺️ Roadmap de Entregas Incrementais (18 PRs) — PolicyPilot AI

Cada item abaixo foi desenhado como uma **fatia vertical fechável em 1 sessão de trabalho** (1 Issue → 1 Branch semântica → commits atômicos → 1 Pull Request com CI verde → Merge na `main`).

> **Convenção de branches:** usamos apenas nomes semânticos descritivos do escopo técnico (ex.: `feat/rag-chat-citations`), **sem** numeração de dias no nome da branch.

---

## Fase 1 — Fundação, Infraestrutura & Segurança (Entregas #1 a #4)

### #1 — Bootstrap do Backend + CI no GitHub Actions
- **Contexto:** `Backend`
- **Branch:** `chore/backend-bootstrap-ci`
- **Título sugerido da Issue:** `chore: bootstrap Spring Boot 4 + Spring AI 2 backend and GitHub Actions CI`
- **Escopo:**
  - Inicializar projeto Maven em `backend/` com **Java 21**, **Spring Boot `4.2.0`** e **Spring AI BOM `2.1.0`** (starters `webmvc`, `validation`, `actuator`, `google-genai`, `google-genai-embedding`).
  - Configurar `application.yml` (lendo `GEMINI_API_KEY` via env var) + `application-test.yml` desabilitando chamadas reais de LLM.
  - Implementar `GlobalExceptionHandler` (`@RestControllerAdvice`) retornando **RFC 7807 (`ProblemDetail`)**.
  - Criar workflow `.github/workflows/ci.yml` executando `mvn test` em `pull_request` e `push` na `main`.
- **Critério de Aceite (DoD):**
  - `mvn test` passa 100% **offline** (sem `GEMINI_API_KEY`).
  - `GET /actuator/health` responde `UP` no teste de contexto.
  - `docs/STATUS.md` atualizado.

### #2 — Docker Compose (`pgvector` + Keycloak) & Schema Inicial Flyway
- **Contexto:** `Backend / Infra`
- **Branch:** `chore/docker-pgvector-keycloak`
- **Título sugerido da Issue:** `chore(infra): add Docker Compose for pgvector and Keycloak with Flyway V1 schema`
- **Escopo:**
  - Criar `infra/docker-compose.yml` com `pgvector/pgvector:pg16` (extensão `vector` habilitada) e `keycloak:26` importando automaticamente `infra/keycloak/policypilot-realm.json`.
  - Provisionar realm `policypilot`, clients (`policypilot-web`, `policypilot-api`), roles (`ROLE_ADMIN`, `ROLE_DEPT_RH`, `ROLE_DEPT_TI`, `ROLE_DEPT_FINANCEIRO`) e 4 usuários demo.
  - Criar migration `V1__init_schema.sql` (`knowledge_documents`, `support_tickets`, `ticket_comments`, `ai_audit_logs`, extensão `vector`).
- **Critério de Aceite (DoD):**
  - `docker compose -f infra/docker-compose.yml up -d` sobe PostgreSQL + Keycloak saudáveis.
  - Teste com Testcontainers (`pgvector/pgvector:pg16`) valida execução limpa da migration `V1`.
  - `docs/STATUS.md` atualizado.

### #3 — Segurança OAuth2 Resource Server & Isolamento de Departamentos
- **Contexto:** `Backend`
- **Branch:** `feat/security-keycloak-oauth2`
- **Título sugerido da Issue:** `feat(security): integrate Keycloak OAuth2 resource server and department JWT resolver`
- **Escopo:**
  - Configurar `spring-boot-starter-oauth2-resource-server` validando JWT do Keycloak.
  - Implementar `JwtAuthConverter` mapeando `realm_access.roles` para `GrantedAuthority`.
  - Criar `CurrentUser` (Java `record`) e `CurrentUserService` para resolver `userId`, `email`, `isAdmin` e `allowedDepartments()` (`GERAL` + departamentos das roles).
  - Proteger rotas `/api/v1/**` e restringir `/api/v1/audit/**` a `ROLE_ADMIN`.
- **Critério de Aceite (DoD):**
  - Testes `@WebMvcTest` / `MockMvc` com `SecurityMockMvcRequestPostProcessors.jwt()` cobrindo `401`, `403` e `200` por role/departamento.
  - `docs/STATUS.md` atualizado.

### #4 — OpenAPI / Swagger UI, CORS & Coleção HTTP
- **Contexto:** `Backend`
- **Branch:** `feat/openapi-swagger-oauth2`
- **Título sugerido da Issue:** `feat(api): configure SpringDoc OpenAPI with OAuth2 security scheme, CORS and HTTP requests`
- **Escopo:**
  - Adicionar `springdoc-openapi-starter-webmvc-ui:3.2.1` com esquema `BearerAuth` / OAuth2 e metadados da API.
  - Configurar CORS liberando `http://localhost:5173` para o futuro Frontend.
  - Criar `backend/requests/policypilot.http` com exemplos de login no Keycloak e chamadas base.
- **Critério de Aceite (DoD):**
  - `/v3/api-docs` e `/swagger-ui.html` acessíveis e testados via `MockMvc`.
  - `docs/STATUS.md` atualizado.

---

## Fase 2 — Base de Conhecimento, Ingestão & RAG com `pgvector` (Entregas #5 a #8)

### #5 — Catálogo de Documentos & Deduplicação Idempotente (`SHA-256`)
- **Contexto:** `Backend`
- **Branch:** `feat/document-catalog-persistence`
- **Título sugerido da Issue:** `feat(documents): implement KnowledgeDocument catalog and SHA-256 idempotent deduplication`
- **Escopo:**
  - Implementar entidade `KnowledgeDocument`, `DocumentDepartment` enum, `DocumentRepository` e `DocumentService`.
  - Criar endpoints `POST /api/v1/documents`, `GET /api/v1/documents`, `GET /api/v1/documents/{id}` e `DELETE /api/v1/documents/{id}` (conforme `docs/API_CONTRACT.md`).
  - Validar extensão (`.pdf`, `.md`), tamanho máximo (`10MB`), autorização por departamento e hash `SHA-256` (retornando `200 OK` + `duplicate: true` quando já existir).
- **Critério de Aceite (DoD):**
  - Testes unitários de deduplicação/validação + teste de integração com Testcontainers PostgreSQL.
  - `docs/STATUS.md` atualizado.

### #6 — Pipeline de Ingestão PDF/Markdown & Vetorização no `pgvector`
- **Contexto:** `Backend`
- **Branch:** `feat/document-ingestion-pgvector`
- **Título sugerido da Issue:** `feat(rag): parse PDF/Markdown documents, chunk text and store Gemini embeddings in pgvector`
- **Escopo:**
  - Integrar `spring-ai-pdf-document-reader` (`PagePdfDocumentReader`) e `spring-ai-tika-document-reader` (Markdown/texto).
  - Aplicar `TokenTextSplitter` anexando metadados ricos (`documentId`, `documentName`, `department`, `page`).
  - Integrar `spring-ai-starter-vector-store-pgvector` (HNSW + `COSINE_DISTANCE`) com `EmbeddingModel` do Gemini (`text-embedding-004`).
  - Implementar exclusão em cascata dos vetores no `DELETE /api/v1/documents/{id}`.
- **Critério de Aceite (DoD):**
  - Testes de integração com Testcontainers (`pgvector/pgvector:pg16`) + `EmbeddingModel` stubado validando gravação e deleção de chunks com metadados.
  - `docs/STATUS.md` atualizado.

### #7 — Chat RAG com Filtro de Departamento & Citações Verificáveis
- **Contexto:** `Backend`
- **Branch:** `feat/rag-chat-citations`
- **Título sugerido da Issue:** `feat(chat): implement department-isolated RAG chat with structured source citations`
- **Escopo:**
  - Implementar `POST /api/v1/chat` usando `ChatClient` + Gemini (`gemini-2.5-flash`).
  - Derivar filtro de departamento **exclusivamente do JWT** (`Filter.Expression` `department in [...]`) na busca do `VectorStore`.
  - Retornar resposta estruturada com `citations[]` (`documentId`, `documentName`, `department`, `page`, `excerpt`, `score`) e `latencyMs`.
- **Critério de Aceite (DoD):**
  - Teste comprovando que usuário de `RH` não recupera documentos de `TI` nem `FINANCEIRO`.
  - Testes offline usando stub determinístico de `ChatModel` e `EmbeddingModel`.
  - `docs/STATUS.md` atualizado.

### #8 — Memória de Conversa (JDBC) & Guardrails Anti-Alucinação
- **Contexto:** `Backend`
- **Branch:** `feat/chat-memory-guardrails`
- **Título sugerido da Issue:** `feat(chat): add PostgreSQL JDBC chat memory, similarity threshold fallback and prompt guardrails`
- **Escopo:**
  - Integrar `spring-ai-starter-model-chat-memory-repository-jdbc` + migration `V2__chat_memory.sql` (se necessário para o schema oficial do JDBC repository).
  - Implementar `GET /api/v1/chat/conversations` e `GET /api/v1/chat/conversations/{id}/messages` isolados por usuário autenticado.
  - Implementar limiar mínimo de similaridade (`grounded = false` + resposta fallback segura quando não houver contexto confiável) e filtro básico contra *prompt injection*.
- **Critério de Aceite (DoD):**
  - Testes cobrindo continuidade de conversa multi-turno, isolamento entre usuários e ativação do fallback quando score < limiar.
  - `docs/STATUS.md` atualizado.

---

## Fase 3 — Helpdesk, Tool Calling, MCP Server & Observabilidade (Entregas #9 a #12)

### #9 — Domínio de Chamados de Suporte (`SupportTicket`)
- **Contexto:** `Backend`
- **Branch:** `feat/support-tickets-domain`
- **Título sugerido da Issue:** `feat(tickets): implement SupportTicket domain, state machine and REST endpoints`
- **Escopo:**
  - Implementar `SupportTicket`, `TicketComment`, geração de protocolo (`PP-XXXX`) e máquina de estados (`OPEN` → `IN_PROGRESS` → `RESOLVED` → `CLOSED`).
  - Expor endpoints `/api/v1/tickets` (`GET`, `POST`, `GET /{id}`, `PATCH /{id}/status`, `POST /{id}/comments`) conforme `docs/API_CONTRACT.md`.
  - Garantir RBAC: solicitante vê seus chamados; `ROLE_ADMIN` e membros do departamento alvo gerenciam a fila.
- **Critério de Aceite (DoD):**
  - Testes unitários de máquina de estados (retornando `409 Conflict` em transição inválida) + testes de integração Testcontainers.
  - `docs/STATUS.md` atualizado.

### #10 — Tool Calling (`@Tool`) no Copiloto + Auditoria de IA
- **Contexto:** `Backend`
- **Branch:** `feat/ai-tool-calling-tickets`
- **Título sugerido da Issue:** `feat(ai): wire Spring AI @Tool ticket actions into Copilot chat and persist AI audit logs`
- **Escopo:**
  - Criar `TicketAgentTools` com métodos `@Tool` para `getTicketStatus`, `listMyTickets` e `createSupportTicket` (marcando `createdByAi = true`).
  - Integrar as `@Tool` ao `ChatClient` respeitando o usuário/permissões do JWT atual e retornando `toolsExecuted[]` no payload de `POST /api/v1/chat`.
  - Persistir cada interação do copiloto na tabela `ai_audit_logs`.
- **Critério de Aceite (DoD):**
  - Testes verificando invocação das `@Tool`, criação de chamado no banco e registro em `ai_audit_logs` (sem chamar Gemini real).
  - `docs/STATUS.md` atualizado.

### #11 — MCP Server Nativo (`spring-ai-starter-mcp-server-webmvc`)
- **Contexto:** `Backend`
- **Branch:** `feat/mcp-server-integration`
- **Título sugerido da Issue:** `feat(mcp): expose policy search and ticket tools via Spring AI MCP Server`
- **Escopo:**
  - Adicionar `spring-ai-starter-mcp-server-webmvc` e configurar endpoint `/mcp`.
  - Expor tools MCP: `search_company_policies`, `get_ticket_status`, `list_my_tickets` e `create_support_ticket`.
  - Documentar exemplos de conexão para Claude Desktop, Cursor e Antigravity em `docs/MCP_GUIDE.md`.
- **Critério de Aceite (DoD):**
  - Teste de integração validando registro e execução das tools MCP no contexto Spring.
  - `docs/API_CONTRACT.md` e `docs/STATUS.md` atualizados.

### #12 — Observabilidade (OpenTelemetry + Micrometer) & API de Auditoria
- **Contexto:** `Backend`
- **Branch:** `feat/observability-opentelemetry-audit`
- **Título sugerido da Issue:** `feat(observability): add OpenTelemetry tracing, AI Micrometer metrics and admin audit endpoint`
- **Escopo:**
  - Integrar `spring-boot-starter-opentelemetry` + métricas customizadas no Micrometer (`policypilot.rag.latency`, `policypilot.rag.fallback.count`, `policypilot.tool.executions`).
  - Implementar `GET /api/v1/audit/ai-usage` restrito a `ROLE_ADMIN`.
  - Adicionar profile opcional `observability` em `infra/docker-compose.yml` (Grafana / OTel LGTM ou Jaeger/Prometheus).
- **Critério de Aceite (DoD):**
  - Testes validando métricas registradas e acesso `403`/`200` no endpoint `/api/v1/audit/ai-usage`.
  - `docs/STATUS.md` atualizado.

---

## Fase 4 — Frontend Web (`React + TypeScript + Vite + Tailwind`) (Entregas #13 a #16)

### #13 — Bootstrap do Frontend & Login Keycloak PKCE
- **Contexto:** `Frontend`
- **Branch:** `feat/frontend-bootstrap-auth`
- **Título sugerido da Issue:** `feat(web): scaffold React + Vite + Tailwind app with Keycloak OIDC PKCE login`
- **Escopo:**
  - Inicializar projeto em `frontend/` com React, TypeScript, Vite e Tailwind CSS.
  - Integrar `keycloak-js` (PKCE flow) com `AuthProvider`, login/logout e exibição do usuário + roles/departamento na barra superior.
  - Criar cliente HTTP tipado com interceptor de `Authorization: Bearer <token>` e tipos alinhados a `docs/API_CONTRACT.md`.
- **Critério de Aceite (DoD):**
  - `npm run build` sem erros de TypeScript.
  - Shell de navegação renderizando rotas protegidas e login funcional contra o Keycloak local.
  - `docs/STATUS.md` atualizado.

### #14 — Tela de Base de Conhecimento (Upload & Gestão de Documentos)
- **Contexto:** `Frontend`
- **Branch:** `feat/frontend-documents-manager`
- **Título sugerido da Issue:** `feat(web): build Knowledge Base documents upload and management page`
- **Escopo:**
  - Implementar `DocumentsPage`: formulário de upload (drag-and-drop PDF/MD + seleção de departamento permitida), feedback visual de duplicidade `SHA-256`, tabela paginada com filtro por departamento e exclusão com confirmação.
- **Critério de Aceite (DoD):**
  - `npm run build` limpo + fluxo completo integrado com `/api/v1/documents`.
  - `docs/STATUS.md` atualizado.

### #15 — Tela do Copiloto IA (Chat, Citações & Tool Badges)
- **Contexto:** `Frontend`
- **Branch:** `feat/frontend-copilot-chat`
- **Título sugerido da Issue:** `feat(web): build Copilot Chat UI with conversation sidebar, source citations and tool badges`
- **Escopo:**
  - Implementar `CopilotChatPage`: sidebar com histórico de conversas (`GET /api/v1/chat/conversations`), mensagens do usuário/assistente, cards expansíveis de citações (documento, página, trecho, score), badges de `@Tool` executadas e indicador visual de `grounded` vs. *fallback*.
- **Critério de Aceite (DoD):**
  - `npm run build` limpo + UX responsiva validada com o backend local.
  - `docs/STATUS.md` atualizado.

### #16 — Painel de Chamados & Visão Admin de Auditoria IA
- **Contexto:** `Frontend`
- **Branch:** `feat/frontend-tickets-audit`
- **Título sugerido da Issue:** `feat(web): build Support Tickets workspace and Admin AI usage audit dashboard`
- **Escopo:**
  - Implementar `TicketsPage` (filtros por status/departamento, abertura manual, detalhe com comentários, transição de status e badge `Aberto via IA`).
  - Implementar `AuditPage` (visível apenas para `ROLE_ADMIN`) consumindo `GET /api/v1/audit/ai-usage`.
- **Critério de Aceite (DoD):**
  - `npm run build` limpo + fluxos de chamados e auditoria validados ponta a ponta.
  - `docs/STATUS.md` atualizado.

---

## Fase 5 — Hardening, Dockerização & Showcase de Portfólio (Entregas #17 a #18)

### #17 — Suite E2E Testcontainers, Seed Demo & Dockerfiles Multi-Stage
- **Contexto:** `Full-Stack`
- **Branch:** `test/e2e-integration-hardening`
- **Título sugerido da Issue:** `test(e2e): add full Testcontainers integration suite, sample policy seed script and production Dockerfiles`
- **Escopo:**
  - Criar suíte E2E no backend exercitando upload → busca vetorial → chat RAG → abertura de chamado via `@Tool` com Testcontainers (`pgvector`).
  - Criar script de seed (`infra/scripts/seed-policies.sh` ou `.ps1`) ingerindo automaticamente os arquivos de `docs/sample-policies/`.
  - Adicionar `Dockerfile` multi-stage para `backend/` e `frontend/` integrados ao `infra/docker-compose.yml` + atualizar CI para buildar frontend também.
- **Critério de Aceite (DoD):**
  - `mvn verify` e `npm run build` verdes no CI; stack completa sobe via Docker Compose.
  - `docs/STATUS.md` atualizado.

### #18 — Showcase Final de Portfólio & Release `v1.0.0`
- **Contexto:** `Docs / Release`
- **Branch:** `docs/portfolio-showcase-release`
- **Título sugerido da Issue:** `docs: finalize portfolio showcase README with architecture diagrams, demo guide and v1.0.0 notes`
- **Escopo:**
  - Polir `README.md` com visão de produto, screenshots/GIFs das telas, instruções de 1 comando (`docker compose up`), guia de uso do MCP Server, trade-offs técnicos e links para os ADRs.
  - Revisar `docs/STATUS.md` (18/18 concluídas) e preparar tag `v1.0.0`.
- **Critério de Aceite (DoD):**
  - Todos os links no `README.md` verificados, documentação 100% consistente com o código entregue.
