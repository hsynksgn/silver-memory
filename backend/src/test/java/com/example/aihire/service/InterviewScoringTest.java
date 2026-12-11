package com.example.aihire.service;

import com.example.aihire.entity.InterviewTurn;
import com.example.aihire.enums.DifficultyLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mülakat puanlama kuralları (Bölüm 6.6): kademeli zorluk geçişi ve zorluk ağırlıklı genel skor.
 */
class InterviewScoringTest {

    @ParameterizedTest(name = "{0} + puan {1} → {2}")
    @CsvSource({
            "EASY, 80, MEDIUM", "MEDIUM, 80, HARD", "HARD, 100, HARD",
            "MEDIUM, 79, MEDIUM", "MEDIUM, 50, MEDIUM",
            "MEDIUM, 49, EASY", "HARD, 0, MEDIUM", "EASY, 10, EASY"
    })
    @DisplayName("Zorluk sınırlarda doğru kademeye geçer, uçlarda kalır")
    void nextDifficulty(DifficultyLevel current, int score, DifficultyLevel expected) {
        assertThat(InterviewService.nextDifficulty(current, score)).isEqualTo(expected);
    }

    @Test
    @DisplayName("Genel skor ağırlıklı ortalamadır, 100'e sınırlanır; cevapsız tur hesaba katılmaz")
    void overallScore() {
        assertThat(InterviewService.overallScore(List.of(
                turn(DifficultyLevel.EASY, 50), turn(DifficultyLevel.MEDIUM, 50), turn(DifficultyLevel.HARD, 50))))
                .isEqualTo(50); // (40 + 50 + 60) / 3
        assertThat(InterviewService.overallScore(List.of(turn(DifficultyLevel.HARD, 100), turn(DifficultyLevel.HARD, 95))))
                .isEqualTo(100); // 120 ve 114 → sınır
        assertThat(InterviewService.overallScore(List.of(turn(DifficultyLevel.MEDIUM, 70), turn(DifficultyLevel.MEDIUM, null))))
                .isEqualTo(70);
        assertThat(InterviewService.overallScore(List.of())).isZero();
    }

    private static InterviewTurn turn(DifficultyLevel difficulty, Integer score) {
        InterviewTurn turn = new InterviewTurn();
        turn.setDifficulty(difficulty);
        turn.setAiScore(score);
        return turn;
    }
}
