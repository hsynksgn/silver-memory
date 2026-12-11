package com.example.aihire.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * PATCH /api/interviews/{sessionId}/share isteğinin gövdesi.
 * true: rapor ilan sahibi İK ile paylaşılır, false: paylaşım geri alınır.
 */
public record ShareInterviewRequest(
        @NotNull(message = "shared alanı zorunludur")
        Boolean shared
) {
}
