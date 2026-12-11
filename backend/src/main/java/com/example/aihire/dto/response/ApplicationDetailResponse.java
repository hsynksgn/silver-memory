package com.example.aihire.dto.response;

import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;

import java.time.Instant;
import java.util.List;

/**
 * Başvurunun tüm ayrıntıları: AI analizi, gerekçe, yol haritası ve doğrulama soruları.
 * CV'nin ham metni ve vektörü bilerek dahil edilmez (PDF ayrı uçtan indirilir).
 */
public record ApplicationDetailResponse(
        Long id,
        Long jobId,
        String jobTitle,
        String companyName,
        ApplicationSource source,
        Long candidateId,
        String candidateFullName,
        String candidateEmail,
        ApplicationStatus status,
        Integer aiMatchScore,
        String aiScoreRationale,
        List<String> aiMatchedSkills,
        List<String> aiStrengths,
        List<String> aiMissingSkills,
        String aiSummary,
        List<RoadmapWeekDto> careerRoadmap,
        List<String> projectVerificationQuestions,
        boolean suspiciousScore,
        String errorMessage,
        int analysisAttempts,
        Instant appliedAt,
        Instant analyzedAt,
        Instant decidedAt
) {
}
