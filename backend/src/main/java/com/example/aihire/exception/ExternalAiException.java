package com.example.aihire.exception;

/**
 * Yapay zekâ servisine (Gemini) yapılan çağrı başarısız oldu.
 * <p>
 * {@code temporary = true}: zaman aşımı, 429 veya 503 gibi geçici bir sorun (503 döner, tekrar denenebilir).<br>
 * {@code temporary = false}: kalıcı hata, örn. geçersiz API anahtarı veya 400 (502 döner).
 */
public class ExternalAiException extends ApiException {

    private final boolean temporary;

    public ExternalAiException(String message, boolean temporary, Throwable cause) {
        super(temporary ? ErrorCode.AI_SERVICE_UNAVAILABLE : ErrorCode.AI_SERVICE_ERROR, message, cause);
        this.temporary = temporary;
    }

    public boolean isTemporary() {
        return temporary;
    }
}
