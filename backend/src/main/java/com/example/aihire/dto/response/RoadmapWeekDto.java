package com.example.aihire.dto.response;

/**
 * 4 haftalık kariyer yol haritasının bir haftası (API yanıtı ve AI şeması için).
 */
public record RoadmapWeekDto(
        int weekNumber,
        String focusTopic,
        String actionableTask,
        String expectedOutcome
) {
}
