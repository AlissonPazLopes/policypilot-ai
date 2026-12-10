package dev.policypilot.document;

/**
 * Chaves padronizadas gravadas em {@code vector_store.metadata} para citações e isolamento por departamento.
 */
public final class DocumentMetadataKeys {

    public static final String DOCUMENT_ID = "documentId";
    public static final String DOCUMENT_NAME = "documentName";
    public static final String TITLE = "title";
    public static final String DEPARTMENT = "department";
    public static final String PAGE = "page";

    private DocumentMetadataKeys() {
    }
}
