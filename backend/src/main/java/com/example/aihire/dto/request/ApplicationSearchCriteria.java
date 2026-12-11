package com.example.aihire.dto.request;

import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;

/**
 * İK'nın başvuru listesi filtreleri ({@code GET /api/applications?jobId=&status=&minScore=&source=}).
 * Tüm alanlar isteğe bağlıdır. Sonuçlar her zaman İK'nın kendi ilanlarıyla sınırlıdır.
 */
public record ApplicationSearchCriteria(Long jobId, ApplicationStatus status, Integer minScore, ApplicationSource source) {
}
