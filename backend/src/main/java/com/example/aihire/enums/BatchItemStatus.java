package com.example.aihire.enums;

/**
 * Toplu yüklemedeki tek bir dosyanın işlenme sonucu.
 * <p>
 * Dosyadan başvuru oluşturulabildiyse ({@link #PROCESSED}) analiz sonucu (ANALYZED / FAILED, skor)
 * başvurudan okunur; bu enum yalnızca "dosya başvuruya dönüştü mü?" sorusunu cevaplar.
 */
public enum BatchItemStatus {
    /** Dosya henüz işlenmedi (kuyrukta) */
    PENDING,
    /** Başvuru oluşturuldu; analiz başvuru üzerinde yürür */
    PROCESSED,
    /** Dosya okunamadı (PDF değil, şifreli, taranmış vb.); başvuru oluşmadı */
    FAILED,
    /** Aynı PDF bu ilana daha önce yüklenmiş; atlandı */
    DUPLICATE
}
