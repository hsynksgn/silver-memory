package com.example.aihire.enums;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Zorluk seviyelerinin kademe kademe değiştiğini doğrular.
 */
class DifficultyLevelTest {

    @Test
    @DisplayName("harder(): bir kademe yukarı, HARD'da sabit kalır")
    void harder() {
        assertThat(DifficultyLevel.EASY.harder()).isEqualTo(DifficultyLevel.MEDIUM);
        assertThat(DifficultyLevel.MEDIUM.harder()).isEqualTo(DifficultyLevel.HARD);
        assertThat(DifficultyLevel.HARD.harder()).isEqualTo(DifficultyLevel.HARD);
    }

    @Test
    @DisplayName("easier(): bir kademe aşağı, EASY'de sabit kalır")
    void easier() {
        assertThat(DifficultyLevel.HARD.easier()).isEqualTo(DifficultyLevel.MEDIUM);
        assertThat(DifficultyLevel.MEDIUM.easier()).isEqualTo(DifficultyLevel.EASY);
        assertThat(DifficultyLevel.EASY.easier()).isEqualTo(DifficultyLevel.EASY);
    }
}
