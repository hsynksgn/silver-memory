package com.example.aihire.dto.response;

import com.example.aihire.enums.DifficultyLevel;

import java.time.Instant;

/**
 * Bir mülakat turu. Henüz cevaplanmamış turda cevap, puan ve geri bildirim alanları null'dır.
 */
public record InterviewTurnResponse(
        int turnNumber,
        DifficultyLevel difficulty,
        String referencedCvProject,
        String questionText,
        String candidateAnswer,
        Integer aiScore,
        TurnFeedbackDto feedback,
        Instant askedAt,
        Instant answeredAt,
        Integer timeSpentSeconds
) {
}
