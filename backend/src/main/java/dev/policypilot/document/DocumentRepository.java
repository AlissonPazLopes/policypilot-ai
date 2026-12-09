package dev.policypilot.document;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repositório Spring Data JPA do catálogo de documentos de políticas internas.
 */
public interface DocumentRepository extends JpaRepository<KnowledgeDocument, UUID> {

    Optional<KnowledgeDocument> findBySha256Hash(String sha256Hash);

    Page<KnowledgeDocument> findByDepartmentIn(Collection<DocumentDepartment> departments, Pageable pageable);

    Page<KnowledgeDocument> findByDepartment(DocumentDepartment department, Pageable pageable);
}
