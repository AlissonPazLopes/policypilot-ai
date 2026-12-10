package dev.policypilot.document;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import dev.policypilot.common.api.BusinessConflictException;
import dev.policypilot.common.api.InvalidRequestException;
import dev.policypilot.common.api.PageResponse;
import dev.policypilot.common.api.ResourceNotFoundException;
import dev.policypilot.common.util.HashUtils;
import dev.policypilot.security.CurrentUser;
import dev.policypilot.security.CurrentUserService;

/**
 * Serviço de catálogo de documentos com isolamento de acesso por departamento (JWT),
 * validação de extensão/tamanho e deduplicação idempotente via {@code SHA-256}.
 */
@Service
public class DocumentService {

    public static final long MAX_FILE_SIZE_BYTES = 10L * 1024 * 1024;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(".pdf", ".md");
    private static final String DEFAULT_MARKDOWN_CONTENT_TYPE = "text/markdown";

    private final DocumentRepository documentRepository;
    private final DocumentIngestionService documentIngestionService;
    private final CurrentUserService currentUserService;
    private final Clock clock;

    public DocumentService(
            DocumentRepository documentRepository,
            DocumentIngestionService documentIngestionService,
            CurrentUserService currentUserService,
            Clock clock) {
        this.documentRepository = documentRepository;
        this.documentIngestionService = documentIngestionService;
        this.currentUserService = currentUserService;
        this.clock = clock;
    }

    @Transactional
    public DocumentUploadResult upload(MultipartFile file, String departmentCode, String optionalTitle) {
        CurrentUser currentUser = currentUserService.getCurrentUser();
        DocumentDepartment department = DocumentDepartment.fromCode(departmentCode);
        currentUser.requireDepartmentAccess(department.name());

        ValidatedFile validatedFile = validateFile(file);
        String sha256Hash = HashUtils.sha256Hex(validatedFile.bytes());

        var existingOpt = documentRepository.findBySha256Hash(sha256Hash);
        if (existingOpt.isPresent()) {
            KnowledgeDocument existing = existingOpt.get();
            if (!currentUser.canAccessDepartment(existing.getDepartment().name())) {
                throw new BusinessConflictException("A document with identical content already exists");
            }
            return new DocumentUploadResult(DocumentDetailResponse.from(existing, true), false);
        }

        String title = resolveTitle(optionalTitle, validatedFile.fileName());
        KnowledgeDocument document = new KnowledgeDocument(
                title,
                validatedFile.fileName(),
                validatedFile.contentType(),
                department,
                sha256Hash,
                0,
                DocumentStatus.PENDING,
                currentUser.email(),
                Instant.now(clock));

        KnowledgeDocument saved = documentRepository.saveAndFlush(document);
        int chunkCount = documentIngestionService.ingest(saved, validatedFile.bytes());
        saved.markIndexed(chunkCount);
        KnowledgeDocument indexed = documentRepository.save(saved);
        return new DocumentUploadResult(DocumentDetailResponse.from(indexed, false), true);
    }

    @Transactional(readOnly = true)
    public PageResponse<DocumentSummaryResponse> list(String optionalDepartment, int page, int size) {
        CurrentUser currentUser = currentUserService.getCurrentUser();
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<KnowledgeDocument> result;
        if (StringUtils.hasText(optionalDepartment)) {
            DocumentDepartment department = DocumentDepartment.fromCode(optionalDepartment);
            currentUser.requireDepartmentAccess(department.name());
            result = documentRepository.findByDepartment(department, pageable);
        } else {
            Set<DocumentDepartment> allowed = DocumentDepartment.fromCodes(currentUser.allowedDepartments());
            result = documentRepository.findByDepartmentIn(allowed, pageable);
        }

        return PageResponse.from(result.map(DocumentSummaryResponse::from));
    }

    @Transactional(readOnly = true)
    public DocumentDetailResponse getById(UUID id) {
        CurrentUser currentUser = currentUserService.getCurrentUser();
        KnowledgeDocument document = findOwnedOrThrow(id, currentUser);
        return DocumentDetailResponse.from(document, false);
    }

    @Transactional
    public void delete(UUID id) {
        CurrentUser currentUser = currentUserService.getCurrentUser();
        KnowledgeDocument document = findOwnedOrThrow(id, currentUser);
        documentIngestionService.deleteVectors(document.getId());
        documentRepository.delete(document);
    }

    private KnowledgeDocument findOwnedOrThrow(UUID id, CurrentUser currentUser) {
        KnowledgeDocument document = documentRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Document", id));
        currentUser.requireDepartmentAccess(document.getDepartment().name());
        return document;
    }

    private static ValidatedFile validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidRequestException("file", "must not be empty");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new InvalidRequestException("file", "must not exceed 10MB");
        }

        String fileName = sanitizeFileName(file.getOriginalFilename());
        String extension = extractAllowedExtension(fileName);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to read uploaded file bytes", ex);
        }

        if (bytes.length == 0) {
            throw new InvalidRequestException("file", "must not be empty");
        }
        if (bytes.length > MAX_FILE_SIZE_BYTES) {
            throw new InvalidRequestException("file", "must not exceed 10MB");
        }

        String contentType = resolveContentType(file.getContentType(), extension);
        return new ValidatedFile(fileName, contentType, bytes);
    }

    private static String sanitizeFileName(String originalFilename) {
        if (!StringUtils.hasText(originalFilename)) {
            throw new InvalidRequestException("file", "must have .pdf or .md extension");
        }
        String trimmed = originalFilename.trim();
        int lastSlash = Math.max(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'));
        String baseName = lastSlash >= 0 ? trimmed.substring(lastSlash + 1) : trimmed;
        if (!StringUtils.hasText(baseName)) {
            throw new InvalidRequestException("file", "must have .pdf or .md extension");
        }
        if (baseName.length() > 255) {
            throw new InvalidRequestException("file", "file name must not exceed 255 characters");
        }
        return baseName;
    }

    private static String extractAllowedExtension(String fileName) {
        int lastDot = fileName.lastIndexOf('.');
        if (lastDot <= 0) {
            throw new InvalidRequestException("file", "must have .pdf or .md extension");
        }
        String extension = fileName.substring(lastDot).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new InvalidRequestException("file", "must have .pdf or .md extension");
        }
        return extension;
    }

    private static String resolveContentType(String rawContentType, String extension) {
        String fallback = ".pdf".equals(extension) ? MediaType.APPLICATION_PDF_VALUE : DEFAULT_MARKDOWN_CONTENT_TYPE;
        if (!StringUtils.hasText(rawContentType)) {
            return fallback;
        }
        String normalized = rawContentType.trim();
        if (MediaType.APPLICATION_OCTET_STREAM_VALUE.equalsIgnoreCase(normalized)) {
            return fallback;
        }
        return normalized.length() > 120 ? normalized.substring(0, 120) : normalized;
    }

    private static String resolveTitle(String optionalTitle, String fileName) {
        if (StringUtils.hasText(optionalTitle)) {
            String trimmed = optionalTitle.trim();
            if (trimmed.length() > 255) {
                throw new InvalidRequestException("title", "must not exceed 255 characters");
            }
            return trimmed;
        }
        int lastDot = fileName.lastIndexOf('.');
        return lastDot > 0 ? fileName.substring(0, lastDot) : fileName;
    }

    private record ValidatedFile(String fileName, String contentType, byte[] bytes) {
    }
}
