package com.example.aihire.dto.response;

import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;

import java.time.Instant;

/**
 * Başvuru listelerinde kullanılan özet bilgi (ayrıntılar için ApplicationDetailResponse).
 *
 * @param candidateId     hesabı olan adayın id'si; İK yüklemelerinde null
 * @param suspiciousScore skor/yetkinlik tutarsızlığı uyarısı
 * @param errorMessage    analiz başarısızsa kullanıcıya gösterilecek mesaj
 */
public record ApplicationResponse(
        Long id,
        Long jobId,
        String jobTitle,
        String companyName,
        ApplicationSource source,
        Long candidateId,
        String candidateFullName,
        ApplicationStatus status,
        Integer aiMatchScore,
        boolean suspiciousScore,
        String errorMessage,
        Instant appliedAt,
        Instant analyzedAt
) {
}
