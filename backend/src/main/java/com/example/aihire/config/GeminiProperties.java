package com.example.aihire.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code gemini.*} ayarları. Model adları koda gömülmez; model kullanımdan kalktığında
 * yalnızca ortam değişkeni ({@code GEMINI_MODEL}, {@code GEMINI_EMBEDDING_MODEL}) değişir.
 *
 * @param api            API anahtarı ve taban adres
 * @param model          metin üretim modeli (generateContent)
 * @param embedding      embedding modeli ve vektör boyutu
 * @param temperature    puanlamada tutarlılık için düşük tutulur (0.2)
 * @param connectTimeout bağlantı kurma zaman aşımı
 * @param readTimeout    yanıt bekleme zaman aşımı
 * @param maxConcurrency aynı anda yapılabilecek en fazla Gemini çağrısı
 * @param syncDeadline   kullanıcının yanıtı beklediği işlemlerde (CV kontrolü, mülakat, profil CV'si, havuz) tüm
 *                       denemelerin toplam süresi; web/mobil istemcinin 150 sn ve Nginx'in 180 sn sınırından kısa
 *                       olmalı ki kullanıcı genel zaman aşımı yerine Türkçe hata mesajı görsün
 */
@ConfigurationProperties(prefix = "gemini")
public record GeminiProperties(
        @DefaultValue Api api,
        String model,
        @DefaultValue Embedding embedding,
        @DefaultValue("0.2") double temperature,
        @DefaultValue("5s") Duration connectTimeout,
        @DefaultValue("60s") Duration readTimeout,
        @DefaultValue("4") int maxConcurrency,
        @DefaultValue("120s") Duration syncDeadline
) {

    /**
     * @param key     {@code x-goog-api-key} header'ında gönderilir; asla loglanmaz
     * @param baseUrl örn. https://generativelanguage.googleapis.com/v1beta
     */
    public record Api(
            String key,
            @DefaultValue("https://generativelanguage.googleapis.com/v1beta") String baseUrl
    ) {

        /** API anahtarı loglara düşmesin diye maskelenir. */
        @Override
        public String toString() {
            return "Api[key=***, baseUrl=" + baseUrl + "]";
        }
    }

    /**
     * @param model      örn. gemini-embedding-001
     * @param dimensions veritabanındaki vector(768) kolonlarıyla aynı olmak zorundadır
     */
    public record Embedding(
            @DefaultValue("gemini-embedding-001") String model,
            @DefaultValue("768") int dimensions
    ) {
    }
}
