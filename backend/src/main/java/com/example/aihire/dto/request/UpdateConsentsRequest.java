package com.example.aihire.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * PATCH /api/users/me/consents isteğinin gövdesi.
 * Yetenek havuzu rızası geri çekildiğinde aday havuz aramalarından hemen çıkar.
 */
public record UpdateConsentsRequest(
        @NotNull(message = "talentPoolConsent alanı zorunludur")
        Boolean talentPoolConsent
) {
}
