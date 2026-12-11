package com.example.aihire.enums;

/**
 * Yapay zekâ çağrısının türü; ai_call_logs tablosunda maliyet ve performans takibi için kullanılır.
 */
public enum AiOperation {
    /** Başvuru veya toplu yükleme CV analizi */
    CV_ANALYSIS,
    /** Kayıt bırakmayan hızlı dış ilan analizi */
    QUICK_ANALYSIS,
    /** Mülakatın ilk sorusunun üretilmesi */
    INTERVIEW_QUESTION,
    /** Cevabın puanlanması + sonraki sorunun üretilmesi */
    INTERVIEW_EVALUATION,
    /** Metnin vektöre çevrilmesi */
    EMBEDDING
}
