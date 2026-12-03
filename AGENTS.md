# AGENTS.md — Guia de Operação e Memória Compartilhada (`PolicyPilot AI`)

> **Propósito:** Este arquivo é a fonte única de verdade para qualquer agente ou chat (Backend, Frontend, Code Review) trabalhando no repositório `policypilot-ai`. Leia-o integralmente antes de propor ou escrever qualquer código.

---

## 1. Visão Geral do Projeto

- **Nome:** `PolicyPilot AI` (`policypilot-ai`)
- **Objetivo:** Plataforma corporativa **Enterprise Knowledge & Helpdesk Copilot** que ingere documentos internos (PDF/Markdown) por departamento (`RH`, `TI`, `FINANCEIRO`), responde dúvidas com **RAG isolado por permissões** e citações verificáveis, executa ações reais em chamados via **Spring AI Tool Calling (`@Tool`)** e expõe ferramentas nativas via **MCP Server**.
- **Repositório alvo:** `https://github.com/AlissonPazLopes/policypilot-ai`

---

## 2. Stack e Versões Verificadas

| Camada | Tecnologia / Versão | Observações |
|---|---|---|
| Linguagem Backend | **Java 21 LTS** | Uso de `record`, `sealed`, pattern matching, virtual threads quando aplicável |
| Framework Backend | **Spring Boot `4.2.0`** | `spring-boot-starter-parent:4.2.0` |
| IA / LLM | **Spring AI `2.1.0`** (`spring-ai-bom:2.1.0`) | `spring-ai-starter-model-google-genai` (`gemini-2.5-flash`) + `spring-ai-starter-model-google-genai-embedding` (`text-embedding-004`) via Google AI Studio API Key |
| Vector Store | **PostgreSQL 16 + `pgvector`** (`pgvector/pgvector:pg16`) | `spring-ai-starter-vector-store-pgvector`, índice `HNSW`, `COSINE_DISTANCE` |
| Leitores de Documentos | **Spring AI PDF & Tika** | `spring-ai-pdf-document-reader` e `spring-ai-tika-document-reader` |
| Memória de Chat | **JDBC Chat Memory** | `spring-ai-starter-model-chat-memory-repository-jdbc` (persistido no PostgreSQL) |
| Protocolo MCP | **Spring AI MCP Server WebMVC** | `spring-ai-starter-mcp-server-webmvc` (endpoint `/mcp`) |
| Segurança / IAM | **Keycloak 26** (OAuth2 / OIDC) | `spring-boot-starter-oauth2-resource-server` + roles `ROLE_ADMIN`, `ROLE_DEPT_RH`, `ROLE_DEPT_TI`, `ROLE_DEPT_FINANCEIRO` |
| Migrations | **Flyway** | `spring-boot-starter-flyway` (migrations imutáveis) |
| OpenAPI / Docs | **SpringDoc OpenAPI `3.2.1`** | `springdoc-openapi-starter-webmvc-ui` |
| Observabilidade | **OpenTelemetry + Micrometer + Actuator** | `spring-boot-starter-opentelemetry` |
| Testes Backend | **JUnit 5 + Mockito + Testcontainers** | Todos os testes devem rodar **offline**, sem `GEMINI_API_KEY` real |
| Frontend | **React + TypeScript + Vite + Tailwind CSS** | Autenticação OIDC PKCE com `keycloak-js` |

---

## 3. Estrutura Planejada do Monorepo

```text
policypilot-ai/
├── .github/
│   ├── ISSUE_TEMPLATE/         # Templates de issues (feature_task, bug_report)
│   ├── PULL_REQUEST_TEMPLATE.md
│   └── workflows/              # CI do GitHub Actions (a partir da Entrega #1)
├── backend/                    # Projeto Maven Spring Boot 4 (Entrega #1+)
├── frontend/                   # Projeto React + TS + Vite + Tailwind (Entrega #13+)
├── infra/                      # Docker Compose, realm Keycloak, configs OTel (Entrega #2+)
├── docs/
│   ├── ADR/                    # Architecture Decision Records
│   ├── sample-policies/        # Políticas fictícias para demonstração RAG
│   ├── API_CONTRACT.md         # Contrato REST + MCP entre Backend e Frontend
│   ├── ARCHITECTURE.md         # Arquitetura detalhada, pacotes, tabelas e segurança
│   ├── CHAT_PROMPTS.md         # Prompts prontos para iniciar chats por contexto
│   ├── GIT_WORKFLOW.md         # Fluxo diário de Issues, Branches, PRs e Merges
│   ├── ROADMAP.md              # Plano de 18 entregas diárias (sem prefixo day-XX)
│   └── STATUS.md               # Memória viva de handoff entre sessões
├── .env.example
├── .gitignore
├── AGENTS.md
└── README.md
```

---

## 4. Protocolo Obrigatório de Início de Sessão (Todo Chat Novo)

Antes de editar ou gerar qualquer arquivo, o agente **DEVE**:
1. Ler `AGENTS.md`, `docs/STATUS.md`, `docs/ARCHITECTURE.md`, `docs/API_CONTRACT.md` e a entrega alvo em `docs/ROADMAP.md`.
2. Verificar o estado do Git com `git status` e `git branch`.
3. **Nunca trabalhar diretamente na branch `main`.** Garantir que está na branch semântica da entrega atual (ex.: `feat/rag-chat-citations`), criada a partir de `main` atualizada.
4. Confirmar quais entregas anteriores já foram concluídas para manter compatibilidade total com migrations, DTOs e endpoints existentes.

---

## 5. Protocolo Obrigatório de Fim de Sessão (Antes do PR)

Antes de declarar a entrega concluída, o agente **DEVE**:
1. Executar o build e os testes automatizados da camada alterada (ex.: `mvn test` / `mvn verify` no backend; `npm run build` / `npm test` no frontend), garantindo **100% de sucesso offline** (sem depender de `GEMINI_API_KEY` real no CI).
2. Atualizar `docs/STATUS.md` marcando a entrega concluída, listando arquivos/endpoints/migrations criados e indicando a próxima entrega.
3. Atualizar `docs/API_CONTRACT.md` caso qualquer endpoint, DTO, status HTTP ou `@Tool`/MCP tool tenha sido criado ou alterado.
4. Conferir `git status` para garantir que nenhum `.env`, chave de API ou artefato de build (`target/`, `node_modules/`, `dist/`) esteja sendo rastreado.

---

## 6. Regras de Engenharia e Convenções

- **Pacote raiz Java:** `dev.policypilot` (`config`, `security`, `document`, `chat`, `ticket`, `mcp`, `audit`, `common`).
- **DTOs:** Sempre utilizar `record` Java imutáveis com Bean Validation (`@NotBlank`, `@NotNull`, etc.). Nunca expor entidades JPA diretamente nos controllers.
- **Tratamento de Erros:** Padronizar todas as respostas de erro com **RFC 7807 (`ProblemDetail`)** via `@RestControllerAdvice`.
- **Banco de Dados & Flyway:** Nunca alterar ou reescrever uma migration Flyway já mergeada; sempre criar a próxima versão (`V1__...`, `V2__...`).
- **Isolamento de Segurança:** O filtro de departamento no `pgvector` e nas `@Tool` de tickets **DEVE** ser derivado exclusivamente do JWT validado no servidor — jamais confiar em `department` ou `userId` enviado no body do chat como autoridade de acesso.
- **Idioma:** Código, identificadores Java/TS, nomes de tabelas, endpoints e commits em **inglês**; documentação, README, mensagens de políticas de exemplo e comentários explicativos em **português** (ou conforme especificado no contrato).
- **Branches e Commits:**
  - Usar **Conventional Commits**: `feat:`, `fix:`, `test:`, `docs:`, `chore:`, `refactor:`.
  - Usar **nomes semânticos de branch** sem marcações numéricas de dias (`day-01`, `dia-01` são **proibidos**). Exemplos válidos: `chore/backend-bootstrap-ci`, `feat/rag-chat-citations`, `feat/frontend-copilot-chat`.
  - Todo PR deve referenciar sua Issue usando `Closes #<numero>`.
