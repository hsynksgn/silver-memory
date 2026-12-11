package com.example.aihire.enums;

/**
 * Mülakat simülasyonu oturumunun durumu.
 */
public enum InterviewStatus {
    /** Oturum sürüyor; aday soruları cevaplıyor */
    IN_PROGRESS,
    /** 5 tur tamamlandı, genel skor hesaplandı */
    COMPLETED,
    /** Oturum süresi (varsayılan 60 dk) doldu */
    EXPIRED
}
