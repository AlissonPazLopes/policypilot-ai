package dev.policypilot.document;

import java.util.List;
import java.util.Locale;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.reader.pdf.config.PdfDocumentReaderConfig;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Component;

import dev.policypilot.common.api.InvalidRequestException;

/**
 * Extrai texto estruturado de arquivos {@code .pdf} (via {@link PagePdfDocumentReader})
 * e {@code .md} (via {@link TikaDocumentReader}).
 */
@Component
public class DocumentContentExtractor {

    public List<Document> extract(byte[] bytes, String fileName) {
        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return fileName;
            }
        };

        try {
            if (fileName != null && fileName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                return new PagePdfDocumentReader(resource, PdfDocumentReaderConfig.defaultConfig()).get();
            }
            return new TikaDocumentReader(resource).get();
        } catch (RuntimeException ex) {
            throw new InvalidRequestException("file", "could not be parsed as a valid PDF or Markdown document");
        }
    }
}
