package com.example.aihire.service;

/**
 * Tek bir mantıksal AI çağrısının (tüm yeniden denemeler dahil) istatistiği.
 * <p>
 * {@code @Retryable} metodu her denemede aynı argümanla yeniden çağırdığı için bu nesne denemeler arasında
 * paylaşılır; böylece {@code ai_call_logs.retry_count} ve son HTTP durumu doğru kaydedilir.
 * Yalnızca tek bir thread tarafından kullanılır.
 */
public class CallStats {

    private int attempts;
    private Integer lastHttpStatus;

    /** Her denemenin başında çağrılır. */
    public void attempt() {
        attempts++;
    }

    public void httpStatus(int status) {
        this.lastHttpStatus = status;
    }

    public int attempts() {
        return attempts;
    }

    /** İlk deneme yeniden deneme sayılmaz. */
    public int retryCount() {
        return Math.max(0, attempts - 1);
    }

    public Integer lastHttpStatus() {
        return lastHttpStatus;
    }
}
