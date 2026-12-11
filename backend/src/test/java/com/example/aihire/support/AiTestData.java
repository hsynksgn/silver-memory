package com.example.aihire.support;

import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.RoadmapWeekDto;
import com.example.aihire.service.JobContext;

import java.util.List;

/**
 * AI katmanı testleri için hazır nesneler.
 */
public final class AiTestData {

    private AiTestData() {
    }

    public static JobContext javaJob() {
        return new JobContext("Java Backend Geliştirici", "Örnek A.Ş.", "Mikroservis mimarisinde backend geliştirme.",
                List.of("Java", "Spring Boot", "PostgreSQL", "Docker", "Kubernetes"), 3);
    }

    /** Doğrulamadan geçen bir analiz sonucu. */
    public static AiAnalysisResult validAnalysis(int score) {
        return new AiAnalysisResult("Ayşe Yılmaz", score, "Gerekçe cümlesi.",
                List.of("Java", "Spring Boot"), List.of("Güçlü yön 1", "Güçlü yön 2"), List.of("Kubernetes"),
                "Özet.", List.of(
                new RoadmapWeekDto(1, "Konu 1", "Görev 1", "Çıktı 1"),
                new RoadmapWeekDto(2, "Konu 2", "Görev 2", "Çıktı 2"),
                new RoadmapWeekDto(3, "Konu 3", "Görev 3", "Çıktı 3"),
                new RoadmapWeekDto(4, "Konu 4", "Görev 4", "Çıktı 4")),
                List.of("Soru 1?", "Soru 2?", "Soru 3?"));
    }
}
