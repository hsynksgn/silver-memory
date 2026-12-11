package com.example.aihire.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * PATCH /api/jobs/{id}/status isteğinin gövdesi: {@code {"active": false}} ilanı kapatır.
 */
public record UpdateJobStatusRequest(
        @NotNull(message = "active alanı zorunludur")
        Boolean active
) {
}
