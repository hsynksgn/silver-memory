package com.example.aihire.dto.response;

import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;

import java.util.List;

/**
 * Karşılaştırma matrisinde bir adayın satırı.
 */
public record CandidateComparisonDto(
        Long applicationId,
        String candidateFullName,
        ApplicationSource source,
        ApplicationStatus status,
        Integer aiMatchScore,
        String aiScoreRationale,
        List<String> matchedSkills,
        List<String> missingSkills,
        List<String> strengths,
        List<String> projectVerificationQuestions,
        boolean suspiciousScore
) {
}
