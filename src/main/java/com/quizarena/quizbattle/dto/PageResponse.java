package com.quizarena.quizbattle.dto;

import java.util.List;

/**
 * Paginated response wrapper for question bank queries.
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
}
