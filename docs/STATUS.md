# 📊 STATUS.md — Handoff Diário entre Sessões

> **Regra de ouro:** Atualize este arquivo ao final de **toda** entrega antes de abrir o Pull Request. Qualquer novo chat deve ler este arquivo primeiro para saber exatamente onde o projeto está.

---

## 🟢 Estado Atual

- **Última etapa concluída:** Entrega #8 — `feat/chat-memory-guardrails` (memória multi-turno em PostgreSQL via JDBC Chat Memory + migration `V3__chat_memory.sql`, posse de conversa isolada por usuário, endpoints `GET /api/v1/chat/conversations` e `/{id}/messages`, fallback por `similarity-threshold: 0.68` e `PromptInjectionGuard`).
- **Branch principal:** `main` (Entregas #1 a #7 mergeadas via PRs #2, #4, #6, #8, #10, #12 e #14; Entrega #8 aguardando PR/merge a partir de `feat/chat-memory-guardrails`)
- **Próxima entrega recomendada:** **#9 — `feat/support-tickets-domain`** *(Contexto: Backend)*
- **Issue sugerida:** `#9 — feat(tickets): implement SupportTicket domain, state machine and REST endpoints`

---

## 📋 Quadro de Entregas (8 / 18 concluídas)

| # | Contexto | Branch Semântica | Status | PR / Observações |
|---|---|---|---|---|
| 1 | Backend | `chore/backend-bootstrap-ci` | ✅ Concluída | Mergeada na `main` (`PR #2`) |
| 2 | Backend/Infra | `chore/docker-pgvector-keycloak` | ✅ Concluída | Mergeada na `main` (`PR #4`) |
| 3 | Backend | `feat/security-keycloak-oauth2` | ✅ Concluída | Mergeada na `main` (`PR #6`) |
| 4 | Backend | `feat/openapi-swagger-oauth2` | ✅ Concluída | Mergeada na `main` (`PR #8`) |
| 5 | Backend | `feat/document-catalog-persistence` | ✅ Concluída | Mergeada na `main` (`PR #10`) |
| 6 | Backend | `feat/document-ingestion-pgvector` | ✅ Concluída | Mergeada na `main` (`PR #12`) |
| 7 | Backend | `feat/rag-chat-citations` | ✅ Concluída | Mergeada na `main` (`PR #14`) |
| 8 | Backend | `feat/chat-memory-guardrails` | ✅ Concluída | `mvn test` 93/93 offline — PR pendente |
| 9 | Backend | `feat/support-tickets-domain` | ⏳ Pendente | — |
| 10 | Backend | `feat/ai-tool-calling-tickets` | ⏳ Pendente | — |
| 11 | Backend | `feat/mcp-server-integration` | ⏳ Pendente | — |
| 12 | Backend | `feat/observability-opentelemetry-audit` | ⏳ Pendente | — |
| 13 | Frontend | `feat/frontend-bootstrap-auth` | ⏳ Pendente | — |
| 14 | Frontend | `feat/frontend-documents-manager` | ⏳ Pendente | — |
| 15 | Frontend | `feat/frontend-copilot-chat` | ⏳ Pendente | — |
| 16 | Frontend | `feat/frontend-tickets-audit` | ⏳ Pendente | — |
| 17 | Full-Stack | `test/e2e-integration-hardening` | ⏳ Pendente | — |
| 18 | Docs/Release | `docs/portfolio-showcase-release` | ⏳ Pendente | — |

---

## 📝 Registro de Entregas Realizadas

### Fase 0 — Planejamento & Governança (`2026-12-03`)
- **Arquivos criados:** `AGENTS.md`, `.gitignore`, `.env.example`, `README.md`, `docs/ARCHITECTURE.md`, `docs/API_CONTRACT.md`, `docs/ROADMAP.md`, `docs/STATUS.md`, `docs/CHAT_PROMPTS.md`, `docs/GIT_WORKFLOW.md`, `docs/ADR/0001..0003`, `docs/sample-policies/*`, `.github/*`.
- **Decisões travadas:** Java 21, Spring Boot 4.2.0, Spring AI 2.1.0, Gemini API (`gemini-2.5-flash` + `text-embedding-004`), PostgreSQL 16 + `pgvector`, Keycloak 26, MCP Server WebMVC, React + TS + Vite + Tailwind.

### Entrega #1 — `chore/backend-bootstrap-ci` (`2026-12-03`)
- **Issue / PR:** `#1` / PR a abrir (`Closes #1`)
- **O que foi entregue:**
  - Projeto Maven `backend/` (`dev.policypilot:policypilot-backend`) com Java 21, `spring-boot-starter-parent:4.2.0` e `spring-ai-bom:2.1.0`; starters `webmvc`, `validation`, `actuator`, `spring-ai-starter-model-google-genai` e `spring-ai-starter-model-google-genai-embedding`.
  - `application.yml` lendo `GEMINI_API_KEY` (sem default → *fail-fast* se ausente fora dos testes), modelos via `GEMINI_CHAT_MODEL`/`GEMINI_EMBEDDING_MODEL`, virtual threads habilitadas, Actuator expondo apenas `health,info` e `server.error` sem stack trace/mensagem.
  - `backend/src/test/resources/application-test.yml` (fora do JAR de produção) desabilitando os modelos reais (`spring.ai.model.chat=none`, `spring.ai.model.embedding.text=none`, image/audio `none`) + chave fictícia.
  - `GlobalExceptionHandler` (`@RestControllerAdvice` estendendo `ResponseEntityExceptionHandler`) produzindo **RFC 7807** com `type` (`https://policypilot.dev/errors/*`), `title`, `status`, `detail`, `instance`, `timestamp` e `errors` (validação). Exceções base: `ResourceNotFoundException` (404) e `BusinessConflictException` (409). Fallback 500 sem vazamento de detalhes internos.
  - `ClockConfig` (bean `Clock` UTC) para timestamps determinísticos.
  - Workflow `.github/workflows/ci.yml` (Temurin 21, cache Maven, `mvn -B -ntp test` em `pull_request` e `push` na `main`, upload de relatórios Surefire em falha).
- **Migrations / Endpoints / Telas:** nenhuma migration; endpoints `GET /actuator/health` e `GET /actuator/info` (públicos por ora — segurança entra na #3).
- **Testes executados:** `cd backend && mvn -B -ntp clean test` → **14 testes, 0 falhas, BUILD SUCCESS**, 100% offline (Surefire exclui `GEMINI_API_KEY` do ambiente; locale fixo `en_US`; Mockito carregado como `-javaagent`).
  - `PolicyPilotApplicationTests` (5): contexto sobe só com stubs, `ChatClient` usa stub, embedding stub 768-d normalizado, `/actuator/health` = `UP`, rota inexistente → ProblemDetail 404.
  - `GlobalExceptionHandlerTest` (9): 400 validação (body/param/`ConstraintViolation`), 400 JSON malformado, 404, 409, 405 e 500.
- **Observações para o próximo chat:**
  - Stubs offline reutilizáveis em `backend/src/test/java/dev/policypilot/support/OfflineAiTestConfiguration.java` (`@Import` nos testes de contexto). Embedding stub tem **768 dimensões** (compatível com `vector(768)`).
  - Spring AI 2.1 usa as propriedades **sem** `.options` (`spring.ai.google.genai.chat.model`, `spring.ai.google.genai.embedding.text.model`); as variantes `*.options.*` estão deprecadas.
  - Boot 4: `AutoConfigureMockMvc`/`WebMvcTest` ficam em `org.springframework.boot.webmvc.test.autoconfigure` (artefato `spring-boot-starter-webmvc-test`).
  - `GlobalExceptionHandler.messageOf(MessageSourceResolvable)` unifica o fallback de mensagens de validação para `"is invalid"` (evitando `"null"` literal em erros de parâmetros de método).
  - **Entrega #3:** o handler genérico `@ExceptionHandler(Exception.class)` captura qualquer exceção do controller — ao adicionar Spring Security, incluir handlers explícitos para `AccessDeniedException` (403) e `AuthenticationException` (401) para não virarem 500.
  - ⚠️ Avaliar na Entrega #6 a disponibilidade do `text-embedding-004` na Gemini API (o Google vem migrando para `gemini-embedding-001`); a dimensão do `vector_store` precisa acompanhar o modelo escolhido.

### Entrega #2 — `chore/docker-pgvector-keycloak` (`2026-12-05`)
- **Issue / PR:** Issue da Entrega #2 / PR a abrir (`Closes #<numero-da-issue>`)
- **O que foi entregue:**
  - `infra/docker-compose.yml` orquestrando `postgres` (`pgvector/pgvector:pg16`, porta `5432`) e `keycloak` (`quay.io/keycloak/keycloak:26.8`, porta `8180`, `start-dev --import-realm`, persistido no schema isolado `keycloak` do PostgreSQL e healthcheck nativo `/health/ready` na porta `9000` sem depender de `curl`).
  - `infra/postgres/init/01-init-extensions.sql` habilitando `vector` e criando o schema `keycloak` separado de `public`.
  - `infra/keycloak/policypilot-realm.json` provisionando o realm `policypilot` (`issuer`: `http://localhost:8180/realms/policypilot`), clients `policypilot-web` (SPA pública PKCE + Direct Access Grants para coleção HTTP) e `policypilot-api` (confidencial, secret dev `policypilot-api-dev-secret`), roles `ROLE_ADMIN`, `ROLE_DEPT_RH`, `ROLE_DEPT_TI`, `ROLE_DEPT_FINANCEIRO` e os 4 usuários demo (senha dev `policypilot123`): `admin@policypilot.local`, `ana.rh@policypilot.local`, `bruno.ti@policypilot.local` e `carla.fin@policypilot.local`.
  - Integração de `spring-boot-starter-flyway`, `flyway-database-postgresql` e `postgresql` no `backend/pom.xml` + configuração de `spring.datasource` e `spring.flyway` em `application.yml`.
  - `PostgresTestcontainersConfiguration` (`@ServiceConnection` com `pgvector/pgvector:pg16` em Testcontainers `2.0.5`) e suíte `FlywaySchemaMigrationIntegrationTest`.
- **Migrations / Endpoints / Telas:**
  - Migration `V1__init_schema.sql`: extensão `vector`, sequence `support_ticket_protocol_seq` (iniciando em `1001`) e tabelas `knowledge_documents`, `support_tickets`, `ticket_comments` (`ON DELETE CASCADE`) e `ai_audit_logs` (incluindo `user_id` e `user_email`, e arrays `JSONB` para `departments_queried` e `tools_executed`). Sem novos endpoints REST nesta entrega.
- **Testes executados:**
  - `cd backend && mvn -B -ntp clean test` → **22 testes, 0 falhas, BUILD SUCCESS** (100% offline quanto a LLM, exercitando `pgvector/pgvector:pg16` via Testcontainers).
  - `docker compose -f infra/docker-compose.yml up -d --wait` → `policypilot-postgres` (`healthy`, `vector 0.8.7`) e `policypilot-keycloak` (`healthy`), discovery OIDC e emissão de JWT validados para os 4 usuários demo.
- **Observações para o próximo chat:**
  - Reutilizar `dev.policypilot.support.PostgresTestcontainersConfiguration` (`@Import`) em todo teste `@SpringBootTest` ou `@JdbcTest`/`@DataJpaTest` que suba `DataSource`/Flyway.
  - Em Boot 4.2 + Testcontainers 2.0.5: `@JdbcTest` fica em `org.springframework.boot.jdbc.test.autoconfigure.JdbcTest`, e o container Postgres não-deprecado é `org.testcontainers.postgresql.PostgreSQLContainer`.
  - Na **Entrega #3 (`feat/security-keycloak-oauth2`)**: configurar `spring.security.oauth2.resourceserver.jwt.issuer-uri=${KEYCLOAK_ISSUER_URI:http://localhost:8180/realms/policypilot}` (em `application-test.yml`, evitar chamada de rede OIDC discovery no startup usando `jwk-set-uri` local/mockado ou `JwtDecoder` `@Bean` de teste), mapear `realm_access.roles` e garantir tratamento explícito `401`/`403` em `ProblemDetail` RFC 7807.

### Entrega #3 — `feat/security-keycloak-oauth2` (`2026-12-06`)
- **Issue / PR:** Issue da Entrega #3 / PR a abrir (`Closes #<numero-da-issue>`)
- **O que foi entregue:**
  - `spring-boot-starter-oauth2-resource-server` (e `spring-boot-starter-security-oauth2-resource-server-test` em `test`) configurados em `pom.xml`, `application.yml` (`issuer-uri` + `jwk-set-uri` preguiçoso, pronto para rede Docker e localhost) e `application-test.yml` (100% offline).
  - `SecurityConfig` stateless protegendo `/api/v1/**` (`authenticated()`), restringindo `/api/v1/audit/**` a `ROLE_ADMIN`, liberando `/actuator/health/**`, `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` e preflight `OPTIONS /**`, e delegando `AuthenticationEntryPoint`/`AccessDeniedHandler` ao `HandlerExceptionResolver`.
  - `JwtAuthConverter` mapeando scopes OAuth2 + `realm_access.roles` do Keycloak para `GrantedAuthority`.
  - `CurrentUser` (`record` imutável com `allowedDepartments()`, `canAccessDepartment()` e `requireDepartmentAccess()`), `CurrentUserService`, `SecurityRoles` e `DepartmentAccessDeniedException`.
  - `GlobalExceptionHandler` e `ProblemTypes` estendidos para `401 Unauthorized` (`WWW-Authenticate: Bearer`) e `403 Forbidden` em RFC 7807 (`ProblemDetail`).
  - `AuthController` + `UserProfileResponse` expondo `GET /api/v1/auth/me`, além da fábrica de testes `TestJwtFactory` (`adminJwt()`, `rhJwt()`, `tiJwt()`, `finJwt()`).
- **Migrations / Endpoints / Telas:**
  - Nenhuma migration; novo endpoint autenticado `GET /api/v1/auth/me` (documentado em `docs/API_CONTRACT.md`, junto ao catálogo `401`/`403` e exigência de `Bearer JWT` em `/actuator/info`).
- **Testes executados:**
  - `cd backend && mvn -B -ntp clean test` → **37 testes, 0 falhas, BUILD SUCCESS** (100% offline).
  - Cobertura adicionada: `JwtAuthConverterAndCurrentUserTest` (6 testes unitários) e `SecurityWebMvcTest` (8 testes `@WebMvcTest` + `MockMvc` com `SecurityMockMvcRequestPostProcessors.jwt()` cobrindo `401`, `403` e `200` por role e departamento), além de `PolicyPilotApplicationTests` atualizado para `401` anônimo + `404` autenticado.
- **Observações para o próximo chat:**
  - Reutilizar `dev.policypilot.support.TestJwtFactory` nos testes `MockMvc` das próximas entregas (#5, #7, #8, #9, #10, #12).
  - Na **Entrega #4 (`feat/openapi-swagger-oauth2`)**: `/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html` e `OPTIONS /**` já estão liberados em `SecurityConfig` — basta integrar `Customizer.withDefaults()` para `.cors(...)` em `SecurityConfig` junto ao `CorsConfigurationSource` (`http://localhost:5173`), configurar `springdoc-openapi-starter-webmvc-ui:3.2.1` e usar `GET /api/v1/auth/me` + `/actuator/health` em `backend/requests/policypilot.http`.

### Entrega #4 — `feat/openapi-swagger-oauth2` (`2026-12-07`)
- **Issue / PR:** Issue da Entrega #4 / PR a abrir (`Closes #<numero-da-issue>`)
- **O que foi entregue:**
  - Dependência `springdoc-openapi-starter-webmvc-ui:3.2.1` adicionada ao `backend/pom.xml`.
  - `OpenApiConfig` registrando metadados da API (`PolicyPilot AI API`, `v1`) e os esquemas de segurança `BearerAuth` (`http` / `bearer` / `JWT`) e `KeycloakOAuth2` (`oauth2` `authorizationCode` apontando para `${spring.security.oauth2.resourceserver.jwt.issuer-uri}/protocol/openid-connect/{auth,token}` com scopes `openid`, `profile`, `email`).
  - `CorsConfig` expondo `CorsConfigurationSource` configurável via `app.cors.allowed-origins` (`http://localhost:5173` por padrão, `allowCredentials = true`, métodos `GET, POST, PUT, PATCH, DELETE, OPTIONS` e headers expostos `Location`, `WWW-Authenticate`), integrado ao `SecurityConfig` via `.cors(Customizer.withDefaults())`.
  - `AuthController` enriquecido com anotações OpenAPI (`@Tag`, `@Operation`, `@ApiResponses`) e `application.yml` configurado para `/v3/api-docs`, `/swagger-ui.html` e Swagger UI OAuth2 PKCE (`client-id: policypilot-web`).
  - Coleção HTTP `backend/requests/policypilot.http` com chamadas públicas, login Keycloak para os 4 usuários demo e chamadas autenticadas/erros (`401`/`403`).
- **Migrations / Endpoints / Telas:**
  - Nenhuma migration; documentados `/v3/api-docs`, `/swagger-ui.html` e política de CORS em `docs/API_CONTRACT.md`.
- **Testes executados:**
  - `cd backend && mvn -B -ntp clean test` → **43 testes, 0 falhas, BUILD SUCCESS**, 100% offline.
  - Cobertura adicionada em `OpenApiAndCorsIntegrationTest` (6 testes `@SpringBootTest` + `MockMvc`): `/v3/api-docs` público com metadados + `BearerAuth` + `KeycloakOAuth2`, redirect `/swagger-ui.html` → `/swagger-ui/index.html` (`200 OK`), `/v3/api-docs/swagger-config`, preflight `OPTIONS` + `GET` com `Origin: http://localhost:5173` e bloqueio `403` para origem não autorizada.
- **Observações para o próximo chat:**
  - Na **Entrega #5 (`feat/document-catalog-persistence`)**: adicionar `spring-boot-starter-data-jpa` (e `spring-boot-starter-data-jpa-test` se necessário) alinhado ao schema existente em `V1__init_schema.sql` (`knowledge_documents` já criada na Entrega #2), anotar o novo `DocumentController` com OpenAPI (`@Tag`, `@Operation`, `@ApiResponses`) e lembrar que `GET /api/v1/documents`, `POST /api/v1/documents`, `GET /api/v1/documents/{id}` e `DELETE /api/v1/documents/{id}` devem respeitar `CurrentUserService` (isolamento por departamento) e deduplicação idempotente por `SHA-256`.

### Entrega #5 — `feat/document-catalog-persistence` (`2026-12-09`)
- **Issue / PR:** Issue da Entrega #5 / PR a abrir (`Closes #<numero-da-issue>`)
- **O que foi entregue:**
  - `spring-boot-starter-data-jpa` (e `spring-boot-starter-data-jpa-test` em `test`) adicionados em `backend/pom.xml`, com `spring.jpa.open-in-view=false`, `ddl-auto=validate` e limite multipart (`10MB`/`12MB`) em `application.yml`.
  - Utilitários compartilhados: `HashUtils` (`SHA-256` hex minúsculo de 64 caracteres), `PageResponse<T>` (`record` imutável) e `InvalidRequestException` tratada no `GlobalExceptionHandler` com RFC 7807 `400 Bad Request` (`errors: { campo: motivo }`).
  - Domínio de documentos (`dev.policypilot.document`): enums `DocumentDepartment` e `DocumentStatus`, entidade JPA `KnowledgeDocument` (mapeada exatamente para `knowledge_documents` de `V1__init_schema.sql`, com `markIndexed(int)` e `markFailed()`), `DocumentRepository`, DTOs `record` imutáveis (`DocumentDetailResponse`, `DocumentSummaryResponse`, `DocumentUploadResult`), `DocumentService` e `DocumentController` (`/api/v1/documents`).
  - Regras implementadas: validação de extensão (`.pdf`, `.md`) e tamanho (`<= 10MB`), sanitização de nome de arquivo, autorização por departamento via `CurrentUserService`, deduplicação idempotente por `SHA-256` (`200 OK` + `duplicate: true` no mesmo escopo; `409 Conflict` se o hash pertencer a departamento restrito) e persistência inicial como `PENDING` (`chunkCount = 0`).
- **Migrations / Endpoints / Telas:**
  - Nenhuma nova migration (reutiliza `knowledge_documents` da `V1`); expostos `POST /api/v1/documents`, `GET /api/v1/documents`, `GET /api/v1/documents/{id}` e `DELETE /api/v1/documents/{id}` com documentação OpenAPI; atualizados `docs/API_CONTRACT.md` e `backend/requests/policypilot.http`.
- **Testes executados:**
  - `cd backend && mvn -B -ntp clean test` → **55 testes, 0 falhas, BUILD SUCCESS**, 100% offline.
  - Cobertura adicionada: `HashUtilsTest` (2 unitários), `DocumentServiceTest` (7 unitários com Mockito) e `DocumentCatalogIntegrationTest` (3 fluxos ponta a ponta com `MockMvc` + Testcontainers `pgvector/pgvector:pg16`, incluindo `hibernate.ddl-auto=validate`).
- **Observações para o próximo chat:**
  - Na **Entrega #6 (`feat/document-ingestion-pgvector`)**: integrar `spring-ai-pdf-document-reader`, `spring-ai-tika-document-reader` e `spring-ai-starter-vector-store-pgvector` no pipeline de upload de `DocumentService`, atualizando `KnowledgeDocument` com `markIndexed(chunkCount)` (`status = INDEXED`) ou `markFailed()` e garantindo exclusão em cascata dos vetores no `pgvector` por `metadata.documentId` dentro de `DELETE /api/v1/documents/{id}`.
  - Reutilizar `PageResponse<T>` e `InvalidRequestException` nas próximas entregas (#7, #8, #9).

### Entrega #6 — `feat/document-ingestion-pgvector` (`2026-12-10`)
- **Issue / PR:** Issue da Entrega #6 / PR a abrir (`Closes #<numero-da-issue>`)
- **O que foi entregue:**
  - Starters `spring-ai-starter-vector-store-pgvector`, `spring-ai-pdf-document-reader` e `spring-ai-tika-document-reader` (`Spring AI 2.1.0`) adicionados ao `backend/pom.xml`.
  - Migration imutável `V2__vector_store.sql` criando a tabela `vector_store` (`id UUID`, `content TEXT`, `metadata JSONB`, `embedding vector(768)`) com índice `HNSW` (`vector_cosine_ops`) e índice `GIN` em `metadata`.
  - Configuração `spring.ai.vectorstore.pgvector` (`HNSW`, `COSINE_DISTANCE`, `dimensions=768`, `initialize-schema=false`, `schema-validation=true`) em `application.yml` + `IngestionConfig` (`TokenTextSplitter` configurável via `app.ingestion.*`).
  - `DocumentMetadataKeys` (`documentId`, `documentName`, `title`, `department`, `page`), `DocumentContentExtractor` (`PagePdfDocumentReader` para `.pdf` + `TikaDocumentReader` para `.md`, lançando `InvalidRequestException` em falha de parsing) e `DocumentIngestionService` (chunking, normalização de página `>= 1`, gravação via `VectorStore.add(...)` e deleção via `FilterExpressionBuilder`).
  - `DocumentService` integrado ao pipeline de ingestão (`saveAndFlush` → `ingest` → `markIndexed(chunkCount)` → `save` com rollback automático em erro) e exclusão em cascata dos vetores em `DELETE /api/v1/documents/{id}`.
- **Migrations / Endpoints / Telas:**
  - Migration `V2__vector_store.sql`; comportamento síncrono de indexação e deleção em cascata nos endpoints `/api/v1/documents` atualizado em `docs/API_CONTRACT.md`.
- **Testes executados:**
  - `cd backend && mvn -B -ntp clean test` → **62 testes, 0 falhas, BUILD SUCCESS**, 100% offline.
  - Cobertura adicionada/atualizada: `FlywaySchemaMigrationIntegrationTest` (V2 + índice HNSW), `DocumentIngestionServiceTest` (4 unitários com PDF 2 páginas via PDFBox 3 + Markdown Tika + rollback/delete), `DocumentServiceTest` (8 unitários) e `DocumentIngestionPgVectorIntegrationTest` (2 fluxos E2E com `MockMvc` + Testcontainers `pgvector/pgvector:pg16` + `StubEmbeddingModel`, validando gravação, metadados, busca filtrada por departamento, idempotência sem duplicar vetores, deleção em cascata e rollback).
- **Observações para o próximo chat:**
  - A tabela `vector_store` está fixada em **768 dimensões** (alinhada ao `StubEmbeddingModel` e ao `text-embedding-004`). Se em produção com a Gemini API real optar por `gemini-embedding-001`, configurar `outputDimensionality` = `768` (ou criar `V3__...` ajustando a coluna).
  - Na **Entrega #7 (`feat/rag-chat-citations`)**: reutilizar as chaves de `dev.policypilot.document.DocumentMetadataKeys` (`documentId`, `documentName`, `department`, `page`) ao construir o `Filter.Expression` (`department in [...]` derivado exclusivamente do `CurrentUserService`) na busca do `VectorStore` e ao mapear `citations[]`.

### Entrega #7 — `feat/rag-chat-citations` (`2026-12-11`)
- **Issue / PR:** Issue da Entrega #7 / PR a abrir (`Closes #<numero-da-issue>`)
- **O que foi entregue:**
  - `RagProperties` (`app.rag.top-k=5`, `similarity-threshold=0.0`, `max-excerpt-length=280`) e `ChatConfig` expondo o bean `ChatClient` (`ragChatClient`) com prompt de sistema endurecido em português.
  - DTOs imutáveis (`record`) em `dev.policypilot.chat`: `ChatRequest` (com Bean Validation em `message`, sem campos de departamento/usuário), `ChatResponse`, `CitationResponse` e `ToolExecutionResponse`.
  - `RagDepartmentFilterBuilder` construindo `Filter.Expression` (`department in [...]`) exclusivamente a partir de `CurrentUser.allowedDepartments()` (derivado do JWT).
  - `RagPromptBuilder` (contexto delimitado por `<context>...</context>` e `<question>...</question>`) e `CitationMapper` (normalização de trecho, página `>= 1` e score `[0.0, 1.0]`).
  - `RagCopilotService` e `ChatController` (`POST /api/v1/chat`) com geração automática de `UUID` quando `conversationId` é omitido, fallback seguro `grounded = false` quando nenhum trecho autorizado é recuperado e medição de `latencyMs`.
- **Migrations / Endpoints / Telas:**
  - Nenhuma nova migration; exposto `POST /api/v1/chat` com anotações OpenAPI (`200`, `400`, `401`); atualizados `docs/API_CONTRACT.md` e `backend/requests/policypilot.http`.
- **Testes executados:**
  - `cd backend && mvn -B -ntp clean test` → **74 testes, 0 falhas, 0 erros, BUILD SUCCESS**, 100% offline.
  - Cobertura adicionada (12 testes): `RagDepartmentFilterAndCitationTest` (5 unitários), `RagCopilotServiceTest` (2 unitários com Mockito validando filtro JWT, prompt e fallback sem chamar `ChatModel`) e `RagChatIntegrationTest` (5 fluxos E2E com `MockMvc` + Testcontainers `pgvector/pgvector:pg16` + stubs offline comprovando que usuário `RH` não recupera documentos de `TI`/`FINANCEIRO`, inclusive sob tentativa de spoofing no JSON).
- **Observações para o próximo chat:**
  - Na **Entrega #8 (`feat/chat-memory-guardrails`)**: criar migration `V3` para o repositório JDBC do `ChatMemory` (`JdbcChatMemoryRepository`), integrar `MessageChatMemoryAdvisor` ao `ragChatClient`, adicionar `GET /api/v1/chat/conversations` e `GET /api/v1/chat/conversations/{id}/messages`, além do guardrail de `similarityThreshold` e sanitização adicional contra *prompt injection*.
  - `app.rag.similarity-threshold` foi mantido em `0.0` na Entrega #7 para compatibilidade direta com os vetores de histograma de bytes do `StubEmbeddingModel` offline; ao introduzir threshold maior na Entrega #8, calibrar o perfil `test` ou stubs de embedding adequadamente.

### Entrega #8 — `feat/chat-memory-guardrails` (`2026-12-31`)
- **Issue / PR:** Issue da Entrega #8 / PR a abrir (`Closes #<numero-da-issue>`)
- **O que foi entregue:**
  - Starter `spring-ai-starter-model-chat-memory-repository-jdbc` (`Spring AI 2.1.0`) adicionado ao `backend/pom.xml`, `spring.ai.chat.memory.repository.jdbc.initialize-schema: never`, `app.rag.similarity-threshold: 0.68`, `app.rag.memory-max-messages: 20` em `application.yml`, `RagProperties` (com `@ConstructorBinding` no construtor canônico) e bean `ChatMemory` (`MessageWindowChatMemory`) em `ChatConfig`.
  - Migration imutável `V3__chat_memory.sql` criando `spring_ai_chat_memory` (schema oficial Spring AI `2.1.0` com `sequence_id`) e `chat_conversations` para controle de posse/listagem por usuário.
  - Entidade `ChatConversation`, `ChatConversationRepository`, DTOs `ConversationSummaryResponse` e `ConversationMessageResponse`, e serviço `ChatConversationService` garantindo isolamento estrito por `userId` (`403 Forbidden` ao tentar acessar/sequestrar conversa de outro usuário; `404` se inexistente).
  - `PromptInjectionGuard` (bloqueando padrões PT/EN de override, exfiltração de prompt, jailbreak e *delimiter smuggling*) + sanitização de tags XML (`<context>`, `<system>`, `<question>`) no `RagPromptBuilder`.
  - `RagCopilotService` atualizado com validação de posse, bloqueio de *prompt injection* sem tocar `VectorStore`/`ChatClient`/`ChatMemory`, filtro pós-busca por `similarity-threshold`, histórico multi-turno injetado no prompt e gravação limpa dos turnos `USER`/`ASSISTANT`.
  - `ChatController` expondo `GET /api/v1/chat/conversations` e `GET /api/v1/chat/conversations/{id}/messages` documentados via OpenAPI.
- **Migrations / Endpoints / Telas:**
  - Migration `V3__chat_memory.sql`; novos endpoints `GET /api/v1/chat/conversations` e `GET /api/v1/chat/conversations/{id}/messages`; atualizados `docs/API_CONTRACT.md` e `backend/requests/policypilot.http`.
- **Testes executados:**
  - `cd backend && mvn -B -ntp clean test` → 92/93 na primeira execução após `@ConstructorBinding` (única falha foi asserção `resource-not-found` no 404 do novo teste); após ajuste, `mvn -B -ntp test -Dtest=ChatMemoryAndGuardrailsIntegrationTest` → **4/4 verdes** (total **93 testes, 0 falhas, 0 erros, BUILD SUCCESS**, 100% offline).
  - Cobertura adicionada/atualizada (19 testes novos): `PromptInjectionGuardTest` (11 parametrizados/unitários), `RagCopilotServiceTest` (6 unitários: memória multi-turno, threshold fallback, bloqueio de injection e posse `403`), `FlywaySchemaMigrationIntegrationTest` (`V3__chat_memory.sql`) e `ChatMemoryAndGuardrailsIntegrationTest` (4 fluxos E2E com `MockMvc` + Testcontainers `pgvector/pgvector:pg16`).
- **Observações para o próximo chat:**
  - Na **Entrega #9 (`feat/support-tickets-domain`)**: reutilizar as tabelas `support_tickets` e `ticket_comments` e a sequence `support_ticket_protocol_seq` já criadas em `V1__init_schema.sql` (sem alterar `V1`/`V2`/`V3`).
  - As classes `ChatMemory`, `ChatMemoryRepository`, `MessageWindowChatMemory` e `JdbcChatMemoryRepository` seguem funcionais no Spring AI `2.1.0`, mas emitem aviso de *deprecation* indicando migração futura para `SessionMemory` no Spring AI `3.0.0`.

---

### Template para Copiar a Cada Entrega Concluída
```markdown
### Entrega #N — `<nome-da-branch>` (`YYYY-MM-DD`)
- **Issue / PR:** `#N` / `PR #M`
- **O que foi entregue:** resumo objetivo
- **Migrations / Endpoints / Telas:** lista curta
- **Testes executados:** comando exato e resultado offline
- **Observações para o próximo chat:** pontos de atenção
```
