package com.example.aihire.dto.response;

import com.example.aihire.enums.ApplicationStatus;

import java.util.Map;

/**
 * İlanın başvuru istatistikleri.
 *
 * @param totalApplications toplam başvuru sayısı
 * @param countsByStatus    durum bazında başvuru sayıları
 * @param averageScore      analiz edilmiş başvuruların ortalama skoru; hiç yoksa null
 * @param scoreDistribution skor aralıklarına göre dağılım (örn. "0-49", "50-74", "75-100")
 */
public record JobStatsResponse(
        Long jobId,
        long totalApplications,
        Map<ApplicationStatus, Long> countsByStatus,
        Double averageScore,
        Map<String, Long> scoreDistribution
) {
}
