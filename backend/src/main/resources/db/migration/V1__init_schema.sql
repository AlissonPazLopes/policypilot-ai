-- =============================================================================
-- V1__init_schema.sql — Schema relacional inicial e extensão pgvector
-- PolicyPilot AI (PostgreSQL 16 + pgvector)
-- ATENÇÃO: Migration imutável. Alterações futuras devem criar V2__..., V3__...
-- =============================================================================

CREATE EXTENSION IF NOT EXISTS vector;

-- -----------------------------------------------------------------------------
-- 1. Catálogo lógico da Base de Conhecimento (deduplicação idempotente SHA-256)
-- -----------------------------------------------------------------------------
CREATE TABLE knowledge_documents (
    id           UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    title        VARCHAR(255) NOT NULL,
    file_name    VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    department   VARCHAR(32)  NOT NULL,
    sha256_hash  VARCHAR(64)  NOT NULL,
    chunk_count  INTEGER      NOT NULL DEFAULT 0,
    status       VARCHAR(32)  NOT NULL,
    uploaded_by  VARCHAR(255) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_knowledge_documents_sha256 UNIQUE (sha256_hash),
    CONSTRAINT chk_knowledge_documents_department
        CHECK (department IN ('RH', 'TI', 'FINANCEIRO', 'GERAL')),
    CONSTRAINT chk_knowledge_documents_chunk_count
        CHECK (chunk_count >= 0),
    CONSTRAINT chk_knowledge_documents_status
        CHECK (status IN ('PENDING', 'INDEXED', 'FAILED'))
);

CREATE INDEX idx_knowledge_documents_dept_created
    ON knowledge_documents (department, created_at DESC);

-- -----------------------------------------------------------------------------
-- 2. Chamados de Helpdesk (abertos manualmente ou via Spring AI @Tool)
-- -----------------------------------------------------------------------------
CREATE SEQUENCE support_ticket_protocol_seq
    START WITH 1001
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

CREATE TABLE support_tickets (
    id              BIGSERIAL    PRIMARY KEY,
    protocol        VARCHAR(32)  NOT NULL,
    title           VARCHAR(200) NOT NULL,
    description     TEXT         NOT NULL,
    department      VARCHAR(32)  NOT NULL,
    priority        VARCHAR(32)  NOT NULL,
    status          VARCHAR(32)  NOT NULL,
    requester_id    VARCHAR(128) NOT NULL,
    requester_email VARCHAR(255) NOT NULL,
    created_by_ai   BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_support_tickets_protocol UNIQUE (protocol),
    CONSTRAINT chk_support_tickets_department
        CHECK (department IN ('RH', 'TI', 'FINANCEIRO', 'GERAL')),
    CONSTRAINT chk_support_tickets_priority
        CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_support_tickets_status
        CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'))
);

CREATE INDEX idx_support_tickets_requester_id
    ON support_tickets (requester_id, created_at DESC);

CREATE INDEX idx_support_tickets_requester_email
    ON support_tickets (requester_email, created_at DESC);

CREATE INDEX idx_support_tickets_dept_status
    ON support_tickets (department, status, created_at DESC);

-- -----------------------------------------------------------------------------
-- 3. Comentários dos Chamados de Suporte
-- -----------------------------------------------------------------------------
CREATE TABLE ticket_comments (
    id           BIGSERIAL    PRIMARY KEY,
    ticket_id    BIGINT       NOT NULL,
    author_id    VARCHAR(128) NOT NULL,
    author_email VARCHAR(255),
    author_role  VARCHAR(64)  NOT NULL,
    body         TEXT         NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_ticket_comments_ticket
        FOREIGN KEY (ticket_id) REFERENCES support_tickets (id) ON DELETE CASCADE
);

CREATE INDEX idx_ticket_comments_ticket_created
    ON ticket_comments (ticket_id, created_at ASC);

-- -----------------------------------------------------------------------------
-- 4. Trilha de Auditoria e Telemetria de Uso do Copiloto IA
-- -----------------------------------------------------------------------------
CREATE TABLE ai_audit_logs (
    id                  UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             VARCHAR(128) NOT NULL,
    user_email          VARCHAR(255) NOT NULL,
    conversation_id     UUID         NOT NULL,
    question_preview    VARCHAR(500) NOT NULL,
    departments_queried JSONB        NOT NULL DEFAULT '[]'::jsonb,
    grounded            BOOLEAN      NOT NULL,
    citations_count     INTEGER      NOT NULL DEFAULT 0,
    tools_executed      JSONB        NOT NULL DEFAULT '[]'::jsonb,
    latency_ms          BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_ai_audit_logs_citations_count
        CHECK (citations_count >= 0),
    CONSTRAINT chk_ai_audit_logs_latency_ms
        CHECK (latency_ms >= 0)
);

CREATE INDEX idx_ai_audit_logs_created_at
    ON ai_audit_logs (created_at DESC);

CREATE INDEX idx_ai_audit_logs_user_id
    ON ai_audit_logs (user_id, created_at DESC);
