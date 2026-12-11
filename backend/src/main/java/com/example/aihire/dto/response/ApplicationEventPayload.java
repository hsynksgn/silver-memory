package com.example.aihire.dto.response;

import com.example.aihire.enums.ApplicationStatus;

/**
 * {@code APPLICATION_ANALYZED} / {@code APPLICATION_FAILED} SSE olayının içeriği.
 * <p>
 * Yalnızca özet bilgi taşır; ayrıntı (yol haritası vb.) {@code GET /api/applications/{id}} ile alınır
 * (SSE bildirim kanalıdır, kaynak doğruluğu REST'tedir).
 */
public record ApplicationEventPayload(
        Long applicationId,
        Long jobId,
        String jobTitle,
        ApplicationStatus status,
        Integer aiMatchScore,
        String errorMessage
) {
}
