package com.example.aihire.enums;

/**
 * SSE ile istemciye gönderilen olay tipleri (Bölüm 6.7). İstemci olayları bu adlarla dinler.
 */
public enum SseEventType {
    /** Başvurunun AI analizi tamamlandı */
    APPLICATION_ANALYZED,
    /** Başvurunun analizi başarısız oldu (hata mesajıyla) */
    APPLICATION_FAILED,
    /** Toplu yüklemede bir dosya işlendi */
    BATCH_PROGRESS,
    /** Toplu yüklemedeki tüm dosyalar işlendi */
    BATCH_COMPLETED
}
