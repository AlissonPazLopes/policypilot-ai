-- ==============================================================================
-- PolicyPilot AI — V3: Memória JDBC do Spring AI 2.1 e posse de conversas
-- ==============================================================================

CREATE TABLE IF NOT EXISTS spring_ai_chat_memory (
    conversation_id VARCHAR(36) NOT NULL,
    content         TEXT        NOT NULL,
    type            VARCHAR(10) NOT NULL CHECK (type IN ('USER', 'ASSISTANT', 'SYSTEM', 'TOOL')),
    "timestamp"     TIMESTAMP   NOT NULL,
    sequence_id     BIGINT      NOT NULL
);

CREATE INDEX IF NOT EXISTS spring_ai_chat_memory_conversation_id_timestamp_idx
    ON spring_ai_chat_memory (conversation_id, "timestamp");

CREATE INDEX IF NOT EXISTS spring_ai_chat_memory_conversation_id_sequence_id_idx
    ON spring_ai_chat_memory (conversation_id, sequence_id);

CREATE TABLE IF NOT EXISTS chat_conversations (
    id            UUID         PRIMARY KEY,
    user_id       VARCHAR(255) NOT NULL,
    user_email    VARCHAR(255) NOT NULL,
    title         VARCHAR(160) NOT NULL,
    message_count INTEGER      NOT NULL DEFAULT 0 CHECK (message_count >= 0),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_chat_conversations_user_updated
    ON chat_conversations (user_id, updated_at DESC);
