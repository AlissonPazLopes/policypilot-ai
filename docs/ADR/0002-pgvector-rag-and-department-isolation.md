# ADR 0002: `pgvector` no PostgreSQL 16 para RAG com Isolamento por Departamento

- **Status:** Aceito
- **Data:** 2026-12-03

## Contexto
O PolicyPilot AI armazena catálogos de documentos, chamados de suporte, memória de conversas e auditoria em PostgreSQL, além de precisar de busca semântica vetorial com controle rígido de acesso por departamento (`RH`, `TI`, `FINANCEIRO`, `GERAL`) e prevenção de alucinações.

## Decisão
1. Utilizar **`pgvector`** dentro do próprio **PostgreSQL 16** (`pgvector/pgvector:pg16`) via `spring-ai-starter-vector-store-pgvector`, com índice **HNSW** e métrica **`COSINE_DISTANCE`**.
2. Garantir ingestão idempotente via hash **`SHA-256`** na tabela `knowledge_documents` antes de gerar embeddings.
3. Aplicar **filtro obrigatório de metadados (`department in [...]`)** derivado exclusivamente do JWT do usuário autenticado em todas as consultas ao `VectorStore`.
4. Aplicar **limiar mínimo de similaridade** (`similarity-threshold`): abaixo dele, retornar resposta explícita de *fallback* (`grounded = false`) sem inventar conteúdo.

## Alternativas Consideradas
- **Banco vetorial dedicado (Qdrant, Milvus, Pinecone):** adicionaria mais um serviço/infraestrutura para manter em sincronia com exclusões transacionais de documentos e chamados.

## Consequências
- **Positivas:**
  - Menos containers no Docker Compose e consistência operacional entre catálogo de documentos, vetores, chamados e memória de chat.
  - Exclusão de documentos remove registros relacionais e embeddings de forma coordenada.
  - Testes de integração reais rodam em um único container Testcontainers (`pgvector/pgvector:pg16`).
- **Negativas / Trade-offs:**
  - Em escalas de dezenas de milhões de vetores, um motor vetorial dedicado ofereceria sharding especializado (fora do escopo corporativo deste produto).
