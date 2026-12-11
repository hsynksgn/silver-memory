package com.example.aihire.enums;

/**
 * Toplu CV yükleme işinin durumu.
 */
public enum BatchStatus {
    /** Dosyalar işleniyor */
    PROCESSING,
    /** Tüm dosyalar hatasız işlendi */
    COMPLETED,
    /** İşlem bitti ama en az bir dosya başarısız oldu */
    COMPLETED_WITH_ERRORS
}
