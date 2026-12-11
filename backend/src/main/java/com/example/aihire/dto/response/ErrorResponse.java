package com.example.aihire.dto.response;

import com.example.aihire.exception.ErrorCode;

import java.time.Instant;
import java.util.List;

/**
 * Tüm hata yanıtlarının standart JSON biçimi.
 * <pre>
 * {
 *   "timestamp": "2026-12-08T10:15:30Z",
 *   "status": 409,
 *   "error": "CONFLICT",
 *   "code": "INVALID_STATE_TRANSITION",
 *   "message": "PROCESSING durumundaki kayıt SHORTLISTED durumuna geçirilemez.",
 *   "path": "/api/applications/42/status",
 *   "fieldErrors": []
 * }
 * </pre>
 *
 * @param timestamp   hatanın oluştuğu an (UTC)
 * @param status      HTTP durum kodu
 * @param error       HTTP durumunun adı (örn. "CONFLICT")
 * @param code        uygulamaya özgü sabit hata kodu (istemci buna göre karar verir)
 * @param message     kullanıcıya gösterilebilecek Türkçe açıklama
 * @param path        hatanın oluştuğu istek yolu
 * @param fieldErrors validation hatalarında alan bazında ayrıntılar; diğer hatalarda boş liste
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        List<FieldError> fieldErrors
) {

    /**
     * Hata koduna göre standart yanıtı oluşturur.
     * GlobalExceptionHandler ve DispatcherServlet'e ulaşmadan yanıt veren güvenlik filtreleri
     * (401, 403, 429) aynı biçimi bu metotla üretir.
     *
     * @param message boşsa kodun varsayılan mesajı kullanılır
     */
    public static ErrorResponse of(ErrorCode code, String message, String path, List<FieldError> fieldErrors) {
        return new ErrorResponse(
                Instant.now(),
                code.getStatus().value(),
                code.getStatus().name(),
                code.name(),
                message != null ? message : code.getDefaultMessage(),
                path,
                fieldErrors != null ? fieldErrors : List.of());
    }

    /**
     * Tek bir alanın validation hatası.
     * Güvenlik için reddedilen değer (örn. şifre) yanıta EKLENMEZ.
     *
     * @param field   alan adı (örn. "email" veya "requiredSkills[2]")
     * @param message hata açıklaması
     */
    public record FieldError(String field, String message) {
    }
}
