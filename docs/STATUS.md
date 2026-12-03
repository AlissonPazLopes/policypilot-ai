# 📊 STATUS.md — Handoff Diário entre Sessões

> **Regra de ouro:** Atualize este arquivo ao final de **toda** entrega antes de abrir o Pull Request. Qualquer novo chat deve ler este arquivo primeiro para saber exatamente onde o projeto está.

---

## 🟢 Estado Atual

- **Última etapa concluída:** Fase 0 — Estruturação inicial do repositório, arquitetura, ADRs, políticas de demonstração, templates do GitHub e plano de 18 entregas.
- **Branch principal:** `main` (repositório local inicializado)
- **Próxima entrega recomendada:** **#1 — `chore/backend-bootstrap-ci`** *(Contexto: Backend)*
- **Issue sugerida:** `#1 — Bootstrap do backend Spring Boot 4 + Spring AI 2 + CI no GitHub Actions`

---

## 📋 Quadro de Entregas (0 / 18 concluídas)

| # | Contexto | Branch Semântica | Status | PR / Observações |
|---|---|---|---|---|
| 1 | Backend | `chore/backend-bootstrap-ci` | ⏳ Pendente | — |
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
