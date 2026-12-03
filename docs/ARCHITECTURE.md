# 🏛️ Arquitetura do Sistema — PolicyPilot AI

Este documento define o desenho técnico oficial do **PolicyPilot AI** (`policypilot-ai`), servindo de referência obrigatória para todas as entregas de **Backend**, **Frontend** e **Infraestrutura**.

---

## 1. Visão Geral e Domínio de Negócio

O sistema modela uma plataforma **Enterprise Knowledge & Helpdesk Copilot** organizada por departamentos corporativos:

| Departamento | Código | Exemplos de Documentos | Exemplos de Chamados |
|---|---|---|---|
| Recursos Humanos | `RH` | Política de férias, benefícios, home office | Dúvida de férias, solicitação de reembolso de curso |
| Tecnologia da Informação | `TI` | Manual de VPN, MFA, SLAs, acesso a sistemas | Reset de MFA, acesso à VPN, erro de permissão |
| Financeiro | `FINANCEIRO` | Reembolso de viagens, nota fiscal, cartões corporativos | Reembolso pendente, aprovação de despesa |
| Geral (Compartilhado) | `GERAL` | Código de conduta e guias acessíveis a todos | Dúvidas institucionais |

---

## 2. Arquitetura Detalhada (Fluxo End-to-End)

```mermaid
flowchart TB
    subgraph ClientLayer["Camada de Apresentação & Clientes"]
        SPA["React 18 + TS + Vite + Tailwind (keycloak-js PKCE)"]
        MCPExt["Clientes MCP Externos (Claude Desktop / Cursor / Antigravity)"]
    end

    subgraph AuthLayer["IAM & Segurança"]
        KC["Keycloak 26 (Realm: policypilot, OIDC / JWT)"]
    end

    subgraph BackendLayer["Spring Boot 4.2 + Spring AI 2.1 (Java 21)"]
        SecFilter["OAuth2 Resource Server + DepartmentResolver"]
        DocCtrl["DocumentController (/api/v1/documents)"]
        ChatCtrl["ChatController (/api/v1/chat)"]
        TicketCtrl["TicketController (/api/v1/tickets)"]
        AuditCtrl["AuditController (/api/v1/audit/ai-usage)"]
        MCPServer["MCP Server WebMVC (/mcp)"]

        IngestSvc["DocumentIngestionService (SHA-256 + PDF/Tika + TokenTextSplitter)"]
        RagSvc["RagCopilotService (ChatClient + Metadata Filter + Guardrails)"]
        TicketTools["TicketAgentTools (@Tool)"]
    end

    subgraph AILayer["Provedor LLM (Google AI Studio)"]
        GeminiEmbed["Gemini Embeddings (text-embedding-004)"]
        GeminiChat["Gemini Chat (gemini-2.5-flash)"]
    end

    subgraph DataLayer["Persistência (PostgreSQL 16 + pgvector)"]
        PGMeta[("Tabelas Relacionais: documents, tickets, audit_logs, chat_memory")]
        PGVec[("vector_store (HNSW + COSINE_DISTANCE)")]
    end

    SPA -->|"1. Login OIDC"| KC
    SPA -->|"2. REST + Bearer JWT"| SecFilter
    MCPExt -->|"MCP Streamable HTTP"| MCPServer

    SecFilter --> DocCtrl & ChatCtrl & TicketCtrl & AuditCtrl
    DocCtrl --> IngestSvc
    IngestSvc -->|"Verifica duplicidade SHA-256"| PGMeta
    IngestSvc -->|"Gera embeddings"| GeminiEmbed
    IngestSvc -->|"Persiste chunks + metadata"| PGVec

    ChatCtrl --> RagSvc
    RagSvc -->|"Busca vetorial filtrada por JWT"| PGVec
    RagSvc -->|"Prompt + Contexto + Memória JDBC"| GeminiChat
    GeminiChat <-->|"Tool Calling (@Tool)"| TicketTools
    TicketTools <--> PGMeta
    RagSvc -->|"Registra latência, grounded, tools"| PGMeta
    MCPServer --> RagSvc & TicketTools
```

---

## 3. Arquitetura de Pacotes (Backend Java)

Pacote raiz: `dev.policypilot`

```text
backend/src/main/java/dev/policypilot/
├── PolicyPilotApplication.java
├── config/                     # OpenAPI, CORS, ChatClient, VectorStore, OTel beans
├── common/
│   ├── api/                    # GlobalExceptionHandler (ProblemDetail RFC 7807), PageResponse
│   └── util/                   # HashUtils (SHA-256), etc.
├── security/                   # SecurityConfig, JwtAuthConverter, CurrentUser, CurrentUserService
├── document/                   # Upload, validação, parser PDF/MD, deduplicação SHA-256, VectorStore
├── chat/                       # RagCopilotService, Guardrails, PromptInjectionFilter, ChatMemory
├── ticket/                     # SupportTicket, TicketComment, TicketStatus state machine, @Tool
├── mcp/                        # PolicyPilotMcpTools (exposição via spring-ai-starter-mcp-server-webmvc)
└── audit/                      # AiAuditLog, AiUsageMetricsService, AuditController
```

---

## 4. Modelo de Dados (PostgreSQL 16 + `pgvector` + Flyway)

Todas as migrations são **imutáveis** e gerenciadas pelo Flyway (`backend/src/main/resources/db/migration/`).

| Tabela | Responsabilidade | Colunas / Índices Chave |
|---|---|---|
| `knowledge_documents` | Catálogo lógico dos documentos ingeridos | `id (UUID PK)`, `title`, `file_name`, `content_type`, `department`, `sha256_hash (UNIQUE)`, `chunk_count`, `status`, `uploaded_by`, `created_at` |
| `vector_store` | Chunks e embeddings gerenciados pelo Spring AI PgVector | `id (UUID PK)`, `content (TEXT)`, `metadata (JSONB)`, `embedding (vector(768))` com índice `HNSW (vector_cosine_ops)` |
| `support_tickets` | Chamados de helpdesk abertos manualmente ou via `@Tool` | `id (BIGSERIAL PK)`, `protocol (UNIQUE)`, `title`, `description`, `department`, `priority`, `status`, `requester_id`, `requester_email`, `created_by_ai (BOOLEAN)`, `created_at`, `updated_at` |
| `ticket_comments` | Histórico de comentários nos chamados | `id (BIGSERIAL PK)`, `ticket_id (FK)`, `author_id`, `author_role`, `body`, `created_at` |
| `spring_ai_chat_memory` | Histórico de conversas persistido pelo JDBC Chat Memory | `conversation_id`, `content`, `type`, `timestamp` |
| `ai_audit_logs` | Auditoria e métricas de execução de IA | `id (UUID PK)`, `user_id`, `conversation_id`, `question_preview`, `departments_queried`, `grounded`, `citations_count`, `tools_executed`, `latency_ms`, `created_at` |

### Regra de Deleção em Cascata
Ao remover um documento via `DELETE /api/v1/documents/{id}`, o backend **DEVE** remover tanto os vetores correspondentes no `vector_store` (via `metadata.documentId`) quanto o registro em `knowledge_documents` dentro da mesma fronteira transacional/operacional.

---

## 5. Segurança, Keycloak OIDC e Isolamento por Departamento

- **Realm Keycloak (`policypilot`):**
  - Client público SPA: `policypilot-web` (Authorization Code Flow + PKCE).
  - Client/Resource Server API: `policypilot-api` (validação via `issuer-uri` / JWKS).
- **Roles mapeadas no JWT (`realm_access.roles`):**
  - `ROLE_ADMIN`: acesso total a todos os departamentos, upload/exclusão de qualquer documento, gestão de todos os chamados e painel de auditoria.
  - `ROLE_DEPT_RH`: acesso a documentos `RH` + `GERAL` e aos próprios chamados (ou chamados do departamento se atendente).
  - `ROLE_DEPT_TI`: acesso a documentos `TI` + `GERAL`.
  - `ROLE_DEPT_FINANCEIRO`: acesso a documentos `FINANCEIRO` + `GERAL`.
- **Usuários de Demonstração (provisionados via `realm-export.json` na Entrega #2):**
  - `admin@policypilot.local` (`ROLE_ADMIN`)
  - `ana.rh@policypilot.local` (`ROLE_DEPT_RH`)
  - `bruno.ti@policypilot.local` (`ROLE_DEPT_TI`)
  - `carla.fin@policypilot.local` (`ROLE_DEPT_FINANCEIRO`)
- **Proteção contra Vazamento Cross-Department:**
  - Em toda consulta RAG, o `RagCopilotService` resolve os departamentos autorizados a partir do `CurrentUser` (extraído do JWT) e aplica um `Filter.Expression` do Spring AI (`department in [...]`) diretamente na consulta do `PgVectorStore`.

---

## 6. Confiabilidade de IA, Guardrails e Testes Offline

1. **Idempotência na Ingestão:** cálculo de hash `SHA-256` do arquivo enviado. Se o hash já existir em `knowledge_documents`, a API não reprocessa embeddings nem duplica vetores (retorna `200 OK` com `duplicate: true` e metadados existentes).
2. **Anti-Alucinação (Similarity Threshold Fallback):**
   - Limiar configurável (ex.: `app.rag.similarity-threshold=0.68`, `top-k=5`).
   - Se nenhum chunk atingir o limiar (e nenhuma tool de chamado for acionada), o serviço responde com `grounded = false` e mensagem padronizada orientando o colaborador a reformular a pergunta ou abrir um chamado.
3. **Proteção Básica contra Prompt Injection:**
   - System prompt endurecido separando instruções de sistema do conteúdo recuperado dos documentos (`<context>...</context>`), mais sanitização/bloqueio de padrões clássicos de override de instruções.
4. **Estratégia de Testes Offline (CI-Safe):**
   - Perfis de teste substituem `ChatModel` e `EmbeddingModel` por stubs determinísticos (`@TestConfiguration`), enquanto a persistência e busca vetorial real são validadas com **Testcontainers (`pgvector/pgvector:pg16`)**.

---

## 7. Arquitetura do Frontend (`frontend/`)

Stack: **React + TypeScript + Vite + Tailwind CSS + `keycloak-js`**.

```text
frontend/src/
├── auth/           # Configuração Keycloak PKCE, AuthProvider, ProtectedRoute
├── api/            # Cliente HTTP tipado com injeção automática do Bearer token
├── types/          # Interfaces espelhando exatamente docs/API_CONTRACT.md
├── components/     # Navbar, Sidebar, CitationCard, ToolBadge, StatusPill
└── pages/
    ├── DocumentsPage.tsx   # Upload PDF/MD, filtro por dept, feedback de duplicidade SHA-256
    ├── CopilotChatPage.tsx # Chat com histórico, citações expansíveis e badges de @Tool
    ├── TicketsPage.tsx     # Listagem, criação manual, transição de status, badge IA
    └── AuditPage.tsx       # Métricas de uso de IA (visível apenas para ROLE_ADMIN)
```
