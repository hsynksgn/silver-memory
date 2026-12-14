package com.example.aihire.service;

import com.example.aihire.config.TransientAiFailurePredicate;
import com.example.aihire.service.GeminiApiModels.EmbedContentResponse;
import com.example.aihire.service.GeminiApiModels.GenerateContentResponse;
import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.Map;

/**
 * Gemini REST API'sine yapılan ham HTTP çağrıları (Bölüm 6.1).
 * <ul>
 *   <li>{@code @Retryable}: yalnızca geçici hatalarda (429, 500, 503, zaman aşımı) 3 kez daha denenir;
 *       bekleme üstel artar (2 sn → 4 sn → 8 sn) ve rastgele sapma (jitter) eklenir ki çok sayıda istek
 *       aynı anda yeniden denenip servisi tekrar boğmasın.</li>
 *   <li>{@code @ConcurrencyLimit}: sınıf düzeyinde; bu bean üzerinden aynı anda en fazla
 *       {@code gemini.max-concurrency} çağrı yapılır, fazlası sırasını bekler (ücretsiz katman limitleri).</li>
 *   <li>{@link AiDeadline}: kullanıcının beklediği çağrılarda yeni deneme yalnızca toplam süre sınırına
 *       sığıyorsa başlar ({@link CallStats#deadline()}).</li>
 * </ul>
 * Hata dönüştürme, yanıt ayrıştırma ve loglama bu sınıfta DEĞİL {@link GeminiService}'tedir; çünkü
 * yeniden deneme kararı ham HTTP hatası üzerinden verilmelidir.
 * Bekleme süreleri testlerde kısaltılabilsin diye property'den okunur.
 */
@Component
@ConcurrencyLimit(limitString = "${gemini.max-concurrency:4}")
public class GeminiClient {

    private final RestClient restClient;

    public GeminiClient(RestClient geminiRestClient) {
        this.restClient = geminiRestClient;
    }

    /** Metin üretimi (structured output). */
    @Retryable(predicate = TransientAiFailurePredicate.class,
            maxRetriesString = "${gemini.retry.max-retries:3}",
            delayString = "${gemini.retry.delay-ms:2000}",
            multiplierString = "${gemini.retry.multiplier:2}",
            maxDelayString = "${gemini.retry.max-delay-ms:8000}",
            jitterString = "${gemini.retry.jitter-ms:500}")
    public GenerateContentResponse generateContent(String model, Map<String, Object> body, CallStats stats) {
        // Süre sınırı yeniden denemeleri de keser: kalan süre bir denemeye yetmiyorsa hiç başlamaz
        stats.deadline().ensureTimeForAttempt();
        stats.attempt();
        try {
            GenerateContentResponse response = restClient.post()
                    .uri("/models/{model}:generateContent", model)
                    .body(body)
                    .retrieve()
                    .body(GenerateContentResponse.class);
            // Yanıt geldi: içerik geçersiz çıksa bile HTTP düzeyinde başarılıdır (ai_call_logs.http_status)
            stats.httpStatus(200);
            return response;
        } catch (RestClientResponseException e) {
            stats.httpStatus(e.getStatusCode().value());
            throw e;
        }
    }

    /** Metnin vektöre çevrilmesi. */
    @Retryable(predicate = TransientAiFailurePredicate.class,
            maxRetriesString = "${gemini.retry.max-retries:3}",
            delayString = "${gemini.retry.delay-ms:2000}",
            multiplierString = "${gemini.retry.multiplier:2}",
            maxDelayString = "${gemini.retry.max-delay-ms:8000}",
            jitterString = "${gemini.retry.jitter-ms:500}")
    public EmbedContentResponse embedContent(String model, Map<String, Object> body, CallStats stats) {
        // Süre sınırı yeniden denemeleri de keser: kalan süre bir denemeye yetmiyorsa hiç başlamaz
        stats.deadline().ensureTimeForAttempt();
        stats.attempt();
        try {
            EmbedContentResponse response = restClient.post()
                    .uri("/models/{model}:embedContent", model)
                    .body(body)
                    .retrieve()
                    .body(EmbedContentResponse.class);
            // Yanıt geldi: içerik geçersiz çıksa bile HTTP düzeyinde başarılıdır (ai_call_logs.http_status)
            stats.httpStatus(200);
            return response;
        } catch (RestClientResponseException e) {
            stats.httpStatus(e.getStatusCode().value());
            throw e;
        }
    }
}
