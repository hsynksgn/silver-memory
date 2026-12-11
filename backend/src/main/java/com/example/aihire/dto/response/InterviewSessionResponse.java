package com.example.aihire.dto.response;

import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.enums.InterviewStatus;

import java.time.Instant;
import java.util.List;

/**
 * Mülakat oturumu ve turları (rapor ekranı).
 */
public record InterviewSessionResponse(
        Long id,
        Long applicationId,
        InterviewStatus status,
        DifficultyLevel currentDifficulty,
        int currentTurn,
        Integer overallScore,
        String summaryFeedback,
        boolean sharedWithRecruiter,
        Instant startedAt,
        Instant completedAt,
        Instant expiresAt,
        List<InterviewTurnResponse> turns
) {
}
