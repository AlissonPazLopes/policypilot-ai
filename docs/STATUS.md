# 📊 STATUS.md — Handoff Diário entre Sessões

> **Regra de ouro:** Atualize este arquivo ao final de **toda** entrega antes de abrir o Pull Request. Qualquer novo chat deve ler este arquivo primeiro para saber exatamente onde o projeto está.

---

## 🟢 Estado Atual

- **Última etapa concluída:** Entrega #1 — `chore/backend-bootstrap-ci` (bootstrap do backend Spring Boot 4.2.0 + Spring AI 2.1.0 + CI GitHub Actions).
- **Branch principal:** `main` (Entrega #1 aguardando PR/merge a partir de `chore/backend-bootstrap-ci`)
- **Próxima entrega recomendada:** **#2 — `chore/docker-pgvector-keycloak`** *(Contexto: Backend/Infra)*
- **Issue sugerida:** `#2 — chore(infra): add Docker Compose for pgvector and Keycloak with Flyway V1 schema`

---

## 📋 Quadro de Entregas (1 / 18 concluídas)

| # | Contexto | Branch Semântica | Status | PR / Observações |
|---|---|---|---|---|
| 1 | Backend | `chore/backend-bootstrap-ci` | ✅ Concluída | `mvn test` 14/14 offline — PR pendente |
| 2 | Backend/Infra | `chore/docker-pgvector-keycloak` | ⏳ Pendente | — |
| 3 | Backend | `feat/security-keycloak-oauth2` | ⏳ Pendente | — |
| 4 | Backend | `feat/openapi-swagger-oauth2` | ⏳ Pendente | — |
| 5 | Backend | `feat/document-catalog-persistence` | ⏳ Pendente | — |
| 6 | Backend | `feat/document-ingestion-pgvector` | ⏳ Pendente | — |
| 7 | Backend | `feat/rag-chat-citations` | ⏳ Pendente | — |
| 8 | Backend | `feat/chat-memory-guardrails` | ⏳ Pendente | — |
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
