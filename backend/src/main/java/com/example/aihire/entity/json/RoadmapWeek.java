package com.example.aihire.entity.json;

/**
 * 4 haftalık kariyer yol haritasının bir haftası.
 * <p>
 * applications.career_roadmap kolonunda JSON dizisi olarak saklanır
 * (Hibernate bu record'u Jackson ile JSON'a çevirir).
 *
 * @param weekNumber      hafta numarası (1..4)
 * @param focusTopic      o haftanın odak konusu (örn. "Docker temelleri")
 * @param actionableTask  yapılacak somut görev
 * @param expectedOutcome hafta sonunda beklenen çıktı
 */
public record RoadmapWeek(
        int weekNumber,
        String focusTopic,
        String actionableTask,
        String expectedOutcome
) {
}
