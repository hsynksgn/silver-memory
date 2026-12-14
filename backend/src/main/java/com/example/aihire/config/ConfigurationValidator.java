package com.example.aihire.config;

import com.example.aihire.util.VectorUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Uygulama başlarken kritik ayarları doğrular (fail-fast).
 * <p>
 * Eksik veya zayıf bir ayarla uygulamanın "çalışıyor gibi görünüp" ilk istekte patlaması yerine,
 * başlatma tüm sorunları listeleyen açık bir mesajla durdurulur:
 * <ul>
 *   <li>{@code JWT_SECRET} en az 256 bit (32 bayt) olmalı,</li>
 *   <li>{@code ai.mock.enabled=false} iken {@code GEMINI_API_KEY} ve {@code GEMINI_MODEL} dolu olmalı,</li>
 *   <li>embedding boyutu veritabanındaki {@code vector(768)} kolonlarıyla aynı olmalı,</li>
 *   <li>süre ve limit değerleri pozitif olmalı.</li>
 * </ul>
 * Hata mesajlarında sırların kendisi ASLA yer almaz.
 */
@Component
public class ConfigurationValidator {

    /** HS256 için gereken en kısa anahtar uzunluğu (256 bit). */
    public static final int MIN_JWT_SECRET_BYTES = 32;

    public ConfigurationValidator(JwtProperties jwt, GeminiProperties gemini, AiProperties ai, AppProperties app) {
        List<String> errors = validate(jwt, gemini, ai, app);
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Uygulama yapılandırması geçersiz, başlatma durduruldu:\n  - "
                    + String.join("\n  - ", errors));
        }
    }

    /** Tüm kuralları kontrol eder ve bulunan sorunların listesini döner (boş liste = geçerli). */
    static List<String> validate(JwtProperties jwt, GeminiProperties gemini, AiProperties ai, AppProperties app) {
        List<String> errors = new ArrayList<>();

        // ---------- JWT ----------
        int secretBytes = jwt.secret() == null ? 0 : jwt.secret().getBytes(StandardCharsets.UTF_8).length;
        if (secretBytes < MIN_JWT_SECRET_BYTES) {
            errors.add("JWT_SECRET en az " + MIN_JWT_SECRET_BYTES + " bayt olmalı (şu an " + secretBytes
                    + " bayt). Üretmek için: openssl rand -base64 48");
        }
        requirePositive(errors, "jwt.expiration", jwt.expiration());

        // ---------- Gemini ----------
        if (!ai.mockEnabled()) {
            if (!StringUtils.hasText(gemini.api().key())) {
                errors.add("GEMINI_API_KEY boş. Gerçek AI çağrıları için anahtar verin veya geliştirmede AI_MOCK_ENABLED=true kullanın.");
            }
            if (!StringUtils.hasText(gemini.model())) {
                errors.add("GEMINI_MODEL boş. Google'ın deprecations sayfasından güncel bir Flash modeli seçin.");
            }
        }
        if (!StringUtils.hasText(gemini.api().baseUrl())) {
            errors.add("gemini.api.base-url boş olamaz.");
        }
        if (gemini.embedding().dimensions() != VectorUtils.DIMENSIONS) {
            errors.add("gemini.embedding.dimensions " + VectorUtils.DIMENSIONS
                    + " olmalı (veritabanı kolonları vector(" + VectorUtils.DIMENSIONS + ")).");
        }
        if (gemini.maxConcurrency() < 1) {
            errors.add("gemini.max-concurrency en az 1 olmalı.");
        }
        requirePositive(errors, "gemini.connect-timeout", gemini.connectTimeout());
        requirePositive(errors, "gemini.read-timeout", gemini.readTimeout());
        // İlk deneme her zaman yapılır; sınır bir denemeden kısaysa kullanıcı isteği yine de sınırı aşar
        if (gemini.syncDeadline() == null
                || gemini.syncDeadline().compareTo(gemini.connectTimeout().plus(gemini.readTimeout())) < 0) {
            errors.add("gemini.sync-deadline en az connect-timeout + read-timeout kadar olmalı.");
        }

        // ---------- Uygulama ----------
        List<String> origins = app.cors().allowedOrigins();
        if (origins == null || origins.stream().noneMatch(StringUtils::hasText)) {
            errors.add("CORS_ALLOWED_ORIGINS en az bir adres içermeli (örn. http://localhost:5173).");
        } else if (origins.stream().anyMatch(o -> o.trim().equals("*"))) {
            errors.add("CORS_ALLOWED_ORIGINS '*' olamaz; web istemcisinin adresini açıkça yazın.");
        }
        if (!StringUtils.hasText(app.storage().path())) {
            errors.add("app.storage.path (CV_STORAGE_PATH) boş olamaz.");
        }
        if (app.batch().maxFiles() < 1) {
            errors.add("app.batch.max-files en az 1 olmalı.");
        }
        if (app.interview().maxSessionsPerApplication() < 1) {
            errors.add("app.interview.max-sessions-per-application en az 1 olmalı.");
        }
        requirePositive(errors, "app.interview.session-ttl", app.interview().sessionTtl());
        requirePositive(errors, "app.sse.ticket-ttl", app.sse().ticketTtl());
        requirePositive(errors, "app.sse.emitter-timeout", app.sse().emitterTimeout());

        return errors;
    }

    private static void requirePositive(List<String> errors, String name, Duration value) {
        if (value == null || value.isZero() || value.isNegative()) {
            errors.add(name + " pozitif bir süre olmalı.");
        }
    }
}
