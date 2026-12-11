package com.example.aihire.exception;

import org.springframework.http.HttpStatus;

/**
 * Uygulamanın döndürebileceği tüm hata kodları.
 * <p>
 * Her kod bir HTTP durumuna ve varsayılan bir Türkçe mesaja bağlıdır. İstemci (React/Flutter)
 * hatayı mesaj metnine göre değil, bu sabit koda göre ayırt etmelidir; mesajlar değişebilir, kodlar değişmez.
 */
public enum ErrorCode {

    // ---------- 400 Bad Request ----------
    /** Bean Validation hataları (alan bazında ayrıntılar fieldErrors içindedir). */
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "İstekteki bazı alanlar geçersiz."),
    /** Okunamayan JSON, eksik parametre veya yanlış tipte değer. */
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "İstek okunamadı. Gönderilen veriyi kontrol edin."),
    /** Genel hatalı istek. */
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Geçersiz istek."),

    // ---------- 401 / 403 ----------
    /** Kimlik doğrulama yok veya token geçersiz (Faz 3'te kullanılır). */
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Bu işlem için giriş yapmalısınız."),
    /**
     * Girişte e-posta veya şifre yanlış. Hangisinin yanlış olduğu bilerek söylenmez;
     * böylece hangi e-postaların kayıtlı olduğu dışarıdan öğrenilemez.
     */
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "E-posta veya şifre hatalı."),
    /** Rol bu işleme yetmiyor. */
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "Bu işlem için yetkiniz yok."),

    // ---------- 404 / 405 ----------
    /** Kaynak yok VEYA isteği yapan kullanıcıya ait değil (varlığı sızdırılmaz). */
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Kayıt bulunamadı."),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Bu HTTP metodu bu adreste desteklenmiyor."),

    // ---------- 409 Conflict ----------
    /** Aynı kayıt zaten var (örn. e-posta kullanımda, ilana zaten başvurulmuş). */
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "Bu kayıt zaten mevcut."),
    /** Başvuru veya mülakat durumu bu işleme izin vermiyor. */
    INVALID_STATE_TRANSITION(HttpStatus.CONFLICT, "Kaydın mevcut durumu bu işleme izin vermiyor."),
    /** Aynı kayıt aynı anda başka bir istekle değiştirildi (optimistic lock). */
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "Kayıt başka bir işlem tarafından değiştirildi. Lütfen yeniden deneyin."),
    /** Veritabanı kısıtı ihlali (beklenmeyen çakışma). */
    DATA_CONFLICT(HttpStatus.CONFLICT, "İşlem mevcut verilerle çakışıyor."),

    // ---------- 413 / 415 ----------
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "Dosya çok büyük. Dosya başına en fazla 5MB yüklenebilir."),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Desteklenmeyen dosya veya içerik türü."),
    /** İstemcinin Accept başlığındaki biçimlerin hiçbiri üretilemiyor (API JSON döner). */
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "İstenen yanıt biçimi desteklenmiyor. API yanıtları JSON biçimindedir."),

    // ---------- 422 Unprocessable ----------
    /** İş kuralı ihlali (örn. profil CV'si olmadan öneri istemek). */
    BUSINESS_RULE_VIOLATION(HttpStatus.UNPROCESSABLE_CONTENT, "İşlem iş kurallarına uymuyor."),
    /** PDF'ten metin çıkarılamadı (taranmış görüntü, şifreli dosya vb.). */
    PDF_PROCESSING_FAILED(HttpStatus.UNPROCESSABLE_CONTENT, "PDF dosyası işlenemedi."),

    // ---------- 429 ----------
    RATE_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "Çok fazla istek gönderdiniz. Lütfen biraz bekleyin."),

    // ---------- 5xx ----------
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Beklenmeyen bir hata oluştu."),
    /** Asenkron iş kuyruğu dolu veya eşzamanlılık sınırı aşıldı; kısa süre sonra tekrar denenebilir. */
    SERVICE_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "Sistem şu anda yoğun. Lütfen birkaç dakika sonra tekrar deneyin."),
    /** Yapay zekâ servisi hata döndü. */
    AI_SERVICE_ERROR(HttpStatus.BAD_GATEWAY, "Yapay zekâ servisi bir hata döndürdü."),
    /** Yapay zekâ yanıtı beklenen şemaya uymadı. */
    AI_INVALID_RESPONSE(HttpStatus.BAD_GATEWAY, "Yapay zekâ servisinden geçersiz bir yanıt alındı."),
    /** Yapay zekâ servisine geçici olarak ulaşılamıyor (zaman aşımı, 503, kota). */
    AI_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Yapay zekâ servisine şu anda ulaşılamıyor. Lütfen daha sonra tekrar deneyin.");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
