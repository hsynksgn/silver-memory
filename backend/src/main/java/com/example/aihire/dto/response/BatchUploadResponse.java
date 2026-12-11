package com.example.aihire.dto.response;

import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.BatchItemStatus;
import com.example.aihire.enums.BatchStatus;

import java.time.Instant;
import java.util.List;

/**
 * Toplu yükleme işinin durumu ve dosya bazında sonuçlar.
 *
 * @param items şu ana kadar başvuru kaydı oluşmuş dosyalar (tekrar eden dosyalar kayıt oluşturmaz, yalnızca sayılır)
 */
public record BatchUploadResponse(
        Long batchId,
        Long jobId,
        int totalFiles,
        int completedCount,
        int failedCount,
        int duplicateCount,
        BatchStatus status,
        Instant createdAt,
        Instant finishedAt,
        List<BatchItemResponse> items
) {

    /**
     * Batch içindeki tek bir dosyanın sonucu.
     *
     * @param itemId            dosya kaydının id'si
     * @param fileName          yüklenen dosyanın adı
     * @param itemStatus        dosyanın işlenme durumu (PENDING, PROCESSED, FAILED, DUPLICATE)
     * @param applicationId     oluşan başvuru (dosya okunamadıysa veya tekrar ediyorsa boş)
     * @param candidateFullName CV'den çıkarılan aday adı
     * @param status            başvurunun analiz durumu (başvuru yoksa boş)
     * @param aiMatchScore      uyum skoru (analiz bitmediyse boş)
     * @param errorMessage      dosya veya analiz hatası
     */
    public record BatchItemResponse(
            Long itemId,
            String fileName,
            BatchItemStatus itemStatus,
            Long applicationId,
            String candidateFullName,
            ApplicationStatus status,
            Integer aiMatchScore,
            String errorMessage
    ) {
    }
}
