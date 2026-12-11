package com.example.aihire.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * İlan bilgisi. Embedding vektörü dışarı verilmez.
 *
 * @param recruiterId ilanı açan İK'nın id'si (istemcinin "bu ilan benim mi" kontrolü için)
 */
public record JobPostingResponse(
        Long id,
        String title,
        String companyName,
        String description,
        List<String> requiredSkills,
        int minExperienceYears,
        boolean active,
        Long recruiterId,
        Instant createdAt,
        Instant updatedAt,
        Instant closedAt
) {
}
