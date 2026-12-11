package com.example.aihire.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

/**
 * Uygulamaya özgü {@code app.*} ayarları (tip güvenli erişim).
 * <p>
 * Her iç kayıtta {@code @DefaultValue} bulunduğu için ilgili property hiç verilmese de
 * alanlar {@code null} olmaz. Başlangıç doğrulaması {@link ConfigurationValidator}'dadır.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue Ai ai,
        @DefaultValue Cors cors,
        @DefaultValue Storage storage,
        @DefaultValue Batch batch,
        @DefaultValue Interview interview,
        @DefaultValue Sse sse,
        @DefaultValue RateLimit rateLimit
) {

    /** @param outputLanguage AI çıktılarının dili (varsayılan Türkçe) */
    public record Ai(@DefaultValue("tr") String outputLanguage) {
    }

    /** @param allowedOrigins web istemcisinin adresleri; virgülle birden fazla verilebilir */
    public record Cors(@DefaultValue("http://localhost:5173") List<String> allowedOrigins) {
    }

    /** @param path orijinal PDF'lerin saklandığı klasör */
    public record Storage(@DefaultValue("./cv-storage") String path) {
    }

    /** @param maxFiles bir toplu yüklemedeki en fazla dosya sayısı */
    public record Batch(@DefaultValue("15") int maxFiles) {
    }

    /**
     * @param maxSessionsPerApplication bir başvuru için açılabilecek toplam oturum sayısı
     * @param sessionTtl                oturumun EXPIRED olmasına kadar geçen süre
     */
    public record Interview(
            @DefaultValue("3") int maxSessionsPerApplication,
            @DefaultValue("60m") Duration sessionTtl
    ) {
    }

    /**
     * @param ticketTtl      tek kullanımlık SSE ticket'ının geçerlilik süresi
     * @param emitterTimeout açık bir SSE bağlantısının en uzun ömrü
     */
    public record Sse(
            @DefaultValue("60s") Duration ticketTtl,
            @DefaultValue("30m") Duration emitterTimeout
    ) {
    }

    /** @param enabled false yapılırsa rate limit tamamen devre dışı kalır (yük testleri için) */
    public record RateLimit(@DefaultValue("true") boolean enabled) {
    }
}
