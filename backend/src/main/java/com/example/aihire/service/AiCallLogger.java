package com.example.aihire.service;

import com.example.aihire.entity.AiCallLog;
import com.example.aihire.enums.AiOperation;
import com.example.aihire.repository.AiCallLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AI çağrılarını {@code ai_call_logs} tablosuna yazar (maliyet ve performans takibi).
 * <p>
 * Prompt ve yanıt içeriği (kişisel veri) SAKLANMAZ; yalnızca süre, token, başarı ve deneme sayısı.
 * Ayrı bir transaction'da yazılır ({@code REQUIRES_NEW}): çağıran işlem geri alınsa bile maliyet kaydı kalır.
 * <p>
 * Loglama hatası asıl işi asla bozmaz. Bu yüzden {@code @Transactional} anotasyonu yerine
 * {@link TransactionTemplate} kullanılır: anotasyonda transaction'ın açılması (örn. bağlantı havuzu dolu)
 * ve commit'i metodun dışında, proxy'de olur ve oradaki hata metot içindeki try/catch'e hiç uğramadan
 * çağırana fırlardı. Çağıran bunu {@code finally} bloğunda çağırdığı için başarılı bir AI sonucunu
 * ezerdi. Burada transaction'ın tamamı try/catch'in içindedir.
 */
@Component
public class AiCallLogger {

    private static final Logger log = LoggerFactory.getLogger(AiCallLogger.class);
    private static final int MODEL_MAX_LENGTH = 50;

    private final AiCallLogRepository repository;
    private final TransactionTemplate transactionTemplate;

    public AiCallLogger(AiCallLogRepository repository, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Çağrıyı kaydeder. Hiçbir koşulda istisna fırlatmaz.
     *
     * @param success yanıt alındı VE ayrıştırılıp doğrulandıysa {@code true}
     */
    public void record(AiOperation operation, String model, Integer promptTokens, Integer outputTokens,
                       long latencyMs, boolean success, CallStats stats) {
        try {
            AiCallLog entry = new AiCallLog();
            entry.setOperation(operation);
            entry.setModel(model == null ? "" : model.length() > MODEL_MAX_LENGTH ? model.substring(0, MODEL_MAX_LENGTH) : model);
            entry.setPromptTokens(promptTokens);
            entry.setOutputTokens(outputTokens);
            entry.setLatencyMs((int) Math.min(Integer.MAX_VALUE, latencyMs));
            entry.setSuccess(success);
            // Son denemenin HTTP durumu (GeminiClient yazar); yanıt hiç gelmediyse (zaman aşımı) null
            entry.setHttpStatus(stats.lastHttpStatus());
            entry.setRetryCount(stats.retryCount());
            transactionTemplate.executeWithoutResult(status -> repository.save(entry));
        } catch (RuntimeException e) {
            log.warn("AI çağrı kaydı yazılamadı ({}): {}", operation, e.getClass().getSimpleName());
        }
    }
}
