package dev.policypilot.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import dev.policypilot.support.PostgresTestcontainersConfiguration;

/**
 * Teste de integração validando a execução limpa da migration {@code V1__init_schema.sql}
 * sobre {@code pgvector/pgvector:pg16} via Testcontainers.
 */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestcontainersConfiguration.class)
@ActiveProfiles("test")
class FlywaySchemaMigrationIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Flyway flyway;

    @Test
    void appliesV1MigrationCleanlyAndPassesFlywayValidation() {
        flyway.validate();

        List<Map<String, Object>> history = jdbcTemplate.queryForList("""
                SELECT version, description, success
                FROM flyway_schema_history
                ORDER BY installed_rank
                """);

        assertThat(history).hasSize(3);
        assertThat(history.get(0))
                .containsEntry("version", "1")
                .containsEntry("description", "init schema")
                .containsEntry("success", true);
        assertThat(history.get(1))
                .containsEntry("version", "2")
                .containsEntry("description", "vector store")
                .containsEntry("success", true);
        assertThat(history.get(2))
                .containsEntry("version", "3")
                .containsEntry("description", "chat memory")
                .containsEntry("success", true);
    }

    @Test
    void enablesPgVectorExtensionAndCosineDistanceOperator() {
        Boolean vectorInstalled = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'vector')",
                Boolean.class);

        Double cosineDistance = jdbcTemplate.queryForObject(
                "SELECT '[1,0,0]'::vector <=> '[1,0,0]'::vector",
                Double.class);

        assertThat(vectorInstalled).isTrue();
        assertThat(cosineDistance).isZero();
    }

    @Test
    void createsAllExpectedDomainTables() {
        List<String> tables = jdbcTemplate.queryForList("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_type = 'BASE TABLE'
                """, String.class);

        assertThat(tables).contains(
                "knowledge_documents",
                "vector_store",
                "spring_ai_chat_memory",
                "chat_conversations",
                "support_tickets",
                "ticket_comments",
                "ai_audit_logs");

        String hnswIndexDef = jdbcTemplate.queryForObject("""
                SELECT indexdef
                FROM pg_indexes
                WHERE schemaname = 'public'
                  AND tablename = 'vector_store'
                  AND indexname = 'idx_vector_store_embedding_hnsw'
                """, String.class);

        assertThat(hnswIndexDef)
                .containsIgnoringCase("USING hnsw")
                .containsIgnoringCase("vector_cosine_ops");
    }

    @Test
    void enforcesKnowledgeDocumentsSha256Uniqueness() {
        String hash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";

        UUID insertedId = jdbcTemplate.queryForObject("""
                INSERT INTO knowledge_documents (title, file_name, content_type, department, sha256_hash, chunk_count, status, uploaded_by)
                VALUES ('Política de Férias', 'rh-politica-ferias.md', 'text/markdown', 'RH', ?, 14, 'INDEXED', 'ana.rh@policypilot.local')
                RETURNING id
                """, UUID.class, hash);

        assertThat(insertedId).isNotNull();

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO knowledge_documents (title, file_name, content_type, department, sha256_hash, chunk_count, status, uploaded_by)
                VALUES ('Cópia', 'copia.md', 'text/markdown', 'RH', ?, 1, 'INDEXED', 'ana.rh@policypilot.local')
                """, hash))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void rejectsInvalidDepartmentInKnowledgeDocuments() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO knowledge_documents (title, file_name, content_type, department, sha256_hash, chunk_count, status, uploaded_by)
                VALUES ('Inválido', 'invalido.md', 'text/markdown', 'MARKETING', '1111111111111111111111111111111111111111111111111111111111111111', 1, 'INDEXED', 'admin@policypilot.local')
                """))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void cascadesCommentDeletionWhenSupportTicketIsDeleted() {
        Long nextNumber = jdbcTemplate.queryForObject(
                "SELECT nextval('support_ticket_protocol_seq')",
                Long.class);
        assertThat(nextNumber).isGreaterThanOrEqualTo(1001L);
        String protocol = "PP-" + nextNumber;

        Long ticketId = jdbcTemplate.queryForObject("""
                INSERT INTO support_tickets (protocol, title, description, department, priority, status, requester_id, requester_email, created_by_ai)
                VALUES (?, 'Acesso à VPN', 'Erro no MFA corporativo', 'TI', 'HIGH', 'OPEN', 'sub-ana-123', 'ana.rh@policypilot.local', TRUE)
                RETURNING id
                """, Long.class, protocol);

        jdbcTemplate.update("""
                INSERT INTO ticket_comments (ticket_id, author_id, author_email, author_role, body)
                VALUES (?, 'sub-bruno-456', 'bruno.ti@policypilot.local', 'ROLE_DEPT_TI', 'Validando o reset de MFA.')
                """, ticketId);

        Integer commentCountBefore = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ticket_comments WHERE ticket_id = ?",
                Integer.class, ticketId);
        assertThat(commentCountBefore).isEqualTo(1);

        jdbcTemplate.update("DELETE FROM support_tickets WHERE id = ?", ticketId);

        Integer commentCountAfter = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM ticket_comments WHERE ticket_id = ?",
                Integer.class, ticketId);
        assertThat(commentCountAfter).isZero();
    }

    @Test
    void rejectsInvalidStatusInSupportTickets() {
        Long nextNumber = jdbcTemplate.queryForObject(
                "SELECT nextval('support_ticket_protocol_seq')",
                Long.class);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO support_tickets (protocol, title, description, department, priority, status, requester_id, requester_email)
                VALUES (?, 'Chamado inválido', 'Status desconhecido', 'TI', 'LOW', 'ARCHIVED', 'sub-ana-123', 'ana.rh@policypilot.local')
                """, "PP-" + nextNumber))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void persistsAiAuditLogsWithJsonbArraysAndRejectsNegativeLatency() {
        UUID conversationId = UUID.randomUUID();

        UUID auditId = jdbcTemplate.queryForObject("""
                INSERT INTO ai_audit_logs (
                    user_id, user_email, conversation_id, question_preview,
                    departments_queried, grounded, citations_count, tools_executed, latency_ms
                )
                VALUES (
                    'sub-ana-123', 'ana.rh@policypilot.local', ?, 'Quantos dias antes solicitar férias?',
                    '["RH", "GERAL"]'::jsonb, TRUE, 2, '["getTicketStatus"]'::jsonb, 680
                )
                RETURNING id
                """, UUID.class, conversationId);

        assertThat(auditId).isNotNull();

        Integer deptCount = jdbcTemplate.queryForObject(
                "SELECT jsonb_array_length(departments_queried) FROM ai_audit_logs WHERE id = ?",
                Integer.class, auditId);
        assertThat(deptCount).isEqualTo(2);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO ai_audit_logs (
                    user_id, user_email, conversation_id, question_preview, grounded, latency_ms
                )
                VALUES ('sub-ana-123', 'ana.rh@policypilot.local', ?, 'Teste', FALSE, -10)
                """, conversationId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
