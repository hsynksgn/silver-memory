package com.example.aihire.exception;

/**
 * Kullanıcı istek kotasını aştı (429).
 * Yanıtta {@code Retry-After} header'ı ile kaç saniye sonra tekrar denenebileceği bildirilir.
 */
public class RateLimitExceededException extends ApiException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds) {
        super(ErrorCode.RATE_LIMIT_EXCEEDED, null);
        // En az 1 saniye: "0 saniye sonra dene" anlamsız olur
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
