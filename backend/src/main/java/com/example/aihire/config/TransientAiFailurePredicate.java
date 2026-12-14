package com.example.aihire.config;

import com.example.aihire.exception.AiDeadlineExceededException;
import com.example.aihire.exception.ExternalAiException;
import org.springframework.resilience.retry.MethodRetryPredicate;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;

import java.lang.reflect.Method;
import java.util.Set;

/**
 * Bir AI çağrısı hatasının yeniden denenmeye değer (geçici) olup olmadığına karar verir.
 * <p>
 * Geçici sayılanlar: HTTP 429 (kota), 500, 503, zaman aşımı / bağlantı hatası
 * ({@link ResourceAccessException}) ve {@code temporary=true} işaretli {@link ExternalAiException}.
 * <br>
 * Kalıcı sayılanlar (yeniden denenmez): 400 (bozuk istek), 401/403 (geçersiz anahtar), 404 (model yok)
 * ve diğer tüm hatalar. Kalıcı hatayı tekrar denemek yalnızca kotayı boşa harcar.
 */
public class TransientAiFailurePredicate implements MethodRetryPredicate {

    private static final Set<Integer> TRANSIENT_STATUS_CODES = Set.of(429, 500, 503);

    @Override
    public boolean shouldRetry(Method method, Throwable throwable) {
        return isTransient(throwable);
    }

    /** Statik sürüm: retry dışındaki yerlerde (örn. hata mesajı seçimi) de kullanılabilir. */
    public static boolean isTransient(Throwable throwable) {
        // Süre sınırı doldu: tekrar denemek sınırı aşmak demektir (hata yine de kullanıcıya 503 olarak döner)
        if (throwable instanceof AiDeadlineExceededException) {
            return false;
        }
        if (throwable instanceof ExternalAiException aiException) {
            return aiException.isTemporary();
        }
        if (throwable instanceof HttpStatusCodeException httpException) {
            return TRANSIENT_STATUS_CODES.contains(httpException.getStatusCode().value());
        }
        // Zaman aşımı, bağlantı reddi gibi G/Ç hataları
        return throwable instanceof ResourceAccessException;
    }
}
