package dev.policypilot.document;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import org.springframework.util.StringUtils;

import dev.policypilot.common.api.InvalidRequestException;

/**
 * Departamentos corporativos suportados para segmentação e isolamento de conhecimento.
 */
public enum DocumentDepartment {
    RH,
    TI,
    FINANCEIRO,
    GERAL;

    /**
     * Converte o código textual de departamento para o enum correspondente.
     *
     * @throws InvalidRequestException caso o código seja nulo, vazio ou desconhecido
     */
    public static DocumentDepartment fromCode(String raw) {
        if (!StringUtils.hasText(raw)) {
            throw new InvalidRequestException("department", "must be one of: RH, TI, FINANCEIRO, GERAL");
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        try {
            return DocumentDepartment.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("department", "Invalid department code");
        }
    }

    /**
     * Converte um conjunto de códigos autorizados (ex.: derivados do JWT) em {@link DocumentDepartment}.
     */
    public static Set<DocumentDepartment> fromCodes(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return Set.of();
        }
        EnumSet<DocumentDepartment> departments = EnumSet.noneOf(DocumentDepartment.class);
        for (String code : codes) {
            if (StringUtils.hasText(code)) {
                departments.add(fromCode(code));
            }
        }
        return Collections.unmodifiableSet(departments);
    }
}
