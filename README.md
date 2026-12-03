# 🧭 PolicyPilot AI

[![Java 21](https://img.shields.io/badge/Java-21_LTS-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring AI 2.1](https://img.shields.io/badge/Spring_AI-2.1.0-6DB33F?style=flat-square&logo=spring&logoColor=white)](https://spring.io/projects/spring-ai)
[![PostgreSQL pgvector](https://img.shields.io/badge/PostgreSQL-16_%2B_pgvector-4169E1?style=flat-square&logo=postgresql&logoColor=white)](https://github.com/pgvector/pgvector)
[![Keycloak 26](https://img.shields.io/badge/IAM-Keycloak_OIDC-4D4D4D?style=flat-square&logo=keycloak&logoColor=white)](https://www.keycloak.org/)
[![MCP Server](https://img.shields.io/badge/Protocol-MCP_Server-7C3AED?style=flat-square)](https://modelcontextprotocol.io/)
[![React + TypeScript](https://img.shields.io/badge/React-TypeScript_%2B_Vite_%2B_Tailwind-61DAFB?style=flat-square&logo=react&logoColor=111)](https://react.dev/)

> **Enterprise Knowledge & Helpdesk Copilot** construído em **Java 21 + Spring Boot 4 + Spring AI + Gemini API + pgvector + Keycloak + MCP Server**, com interface **React + TypeScript + Tailwind**.

> 📌 **Status atual:** Estrutura arquitetural, contratos e roadmap planejados — confira o progresso atualizado em [docs/STATUS.md](docs/STATUS.md).

---

## 🎯 Problema que Resolve

Em empresas médias e grandes, políticas internas de **RH**, **TI** e **Financeiro** ficam espalhadas em PDFs e wikis desatualizadas. Colaboradores perdem tempo abrindo chamados repetitivos, e chatbots genéricos falham por três motivos:
1. **Alucinação:** inventam regras quando não encontram a resposta nos documentos oficiais.
2. **Vazamento de escopo:** um usuário comum não pode consultar documentos restritos de outros departamentos.
3. **Passividade:** apenas respondem texto, sem conseguir consultar ou abrir um chamado real no helpdesk.

O **PolicyPilot AI** resolve os três problemas de ponta a ponta com engenharia Java moderna.

---

## ✨ Principais Capacidades

- **RAG Isolado por Departamento (`pgvector` + HNSW):** ingestão idempotente de PDFs/Markdown com deduplicação `SHA-256`, chunking semântico, embeddings do Google Gemini (`text-embedding-004`) e filtro obrigatório derivado do JWT no PostgreSQL.
- **Respostas com Citações & Anti-Alucinação:** retorna exatamente o nome do documento, página/seção, trecho e score de similaridade; aplica *fallback* explícito abaixo do limiar de confiança.
- **Agentic Tool Calling (`@Tool`):** o copiloto consulta status de chamados reais e abre novos tickets no banco de dados durante a conversa, com trilha de auditoria imutável.
- **MCP Server Nativo (`/mcp`):** expõe a base de políticas e ferramentas de chamados via *Model Context Protocol* para clientes como Claude Desktop, Cursor e Antigravity.
- **Segurança Corporativa (Keycloak OAuth2/OIDC):** autenticação PKCE no frontend e validação de tokens/roles no backend (`ROLE_ADMIN`, `ROLE_DEPT_RH`, `ROLE_DEPT_TI`, `ROLE_DEPT_FINANCEIRO`).
- **Observabilidade (OpenTelemetry + Micrometer):** métricas de latência RAG, taxa de fallback, execuções de tools e traces distribuídos.

---

## 🏗️ Arquitetura em Alto Nível

```mermaid
flowchart LR
    User["Colaborador / Admin"] --> Web["React + Vite + Tailwind (PKCE)"]
    Web --> KC["Keycloak 26 (OAuth2 / OIDC)"]
    Web --> API["Spring Boot 4 API (OAuth2 Resource Server)"]
    MCPClient["Cliente MCP (IDE / Desktop)"] -->|"Streamable HTTP /mcp"| API

    API -->|"Ingestão PDF/MD + SHA-256"| GeminiEmbed["Gemini Embeddings (text-embedding-004)"]
    API -->|"RAG + Tool Calling + Guardrails"| GeminiChat["Gemini Chat (gemini-2.5-flash)"]

    GeminiEmbed --> PG[("PostgreSQL 16 + pgvector (HNSW)")]
    API -->|"Metadados, Tickets, Memória JDBC, Auditoria"| PG
    API -->|"Traces & Métricas"| OTel["OpenTelemetry / Actuator"]
```

Para detalhes de pacotes, schema SQL, fluxo de segurança e guardrails, consulte [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## 📁 Estrutura do Repositório

| Caminho | Responsabilidade |
|---|---|
| `backend/` | API REST Spring Boot 4 + Spring AI + MCP Server *(Entrega #1+)* |
| `frontend/` | Console Web React + TypeScript + Vite + Tailwind *(Entrega #13+)* |
| `infra/` | Docker Compose (`pgvector`, Keycloak, realm exportado, OTel) *(Entrega #2+)* |
| `docs/ARCHITECTURE.md` | Blueprint técnico completo e diagramas |
| `docs/API_CONTRACT.md` | Contrato REST (OpenAPI/JSON) e MCP Tools |
| `docs/ROADMAP.md` | Plano de 18 entregas incrementais com issues e critérios de aceite |
| `docs/STATUS.md` | Handoff vivo entre sessões/chats |
| `docs/ADR/` | Registros de decisões arquiteturais (ADRs) |
| `docs/sample-policies/` | Base de políticas fictícias para demonstração imediata |
| `docs/CHAT_PROMPTS.md` | Prompts de contexto para chats Backend, Frontend e Review |
| `docs/GIT_WORKFLOW.md` | Guia diário de Issues, Branches semânticas, PRs e Merges |

---

## ⚙️ Pré-requisitos Locais (para desenvolvimento)

- **Java 21 LTS** + **Maven 3.9+**
- **Docker & Docker Compose**
- **Node.js 20+** (para o Frontend a partir da fase web)
- **Chave da Gemini API** (tier gratuito via [Google AI Studio](https://aistudio.google.com/apikey))

> Os testes automatizados da aplicação são desenhados para executar **100% offline** com stubs determinísticos de IA e Testcontainers, sem exigir `GEMINI_API_KEY` no CI.
