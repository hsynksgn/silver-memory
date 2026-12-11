package com.example.aihire.enums;

/**
 * Başvurunun yaşam döngüsündeki durumlar.
 * Hangi durumdan hangisine geçilebileceği statemachine paketindeki kurallarla belirlenir (Faz 2).
 */
public enum ApplicationStatus {
    /** CV yüklendi, yapay zekâ analizi sürüyor */
    PROCESSING,
    /** Analiz başarıyla tamamlandı, İK kararı bekleniyor */
    ANALYZED,
    /** Analiz başarısız oldu (PDF okunamadı, AI hatası vb.); yeniden analiz edilebilir */
    FAILED,
    /** İK adayı mülakata çağırdı */
    SHORTLISTED,
    /** İK adayı reddetti */
    REJECTED,
    /** Aday başvurusunu geri çekti */
    WITHDRAWN
}
