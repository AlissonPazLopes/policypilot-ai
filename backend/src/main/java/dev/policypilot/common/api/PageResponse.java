package dev.policypilot.common.api;

import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;

/**
 * Envelope padronizado de respostas paginadas conforme {@code docs/API_CONTRACT.md}.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages) {

    public PageResponse {
        content = content == null ? List.of() : List.copyOf(content);
    }

    public static <T> PageResponse<T> from(Page<T> springPage) {
        Objects.requireNonNull(springPage, "springPage must not be null");
        return new PageResponse<>(
                springPage.getContent(),
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements(),
                springPage.getTotalPages());
    }
}
