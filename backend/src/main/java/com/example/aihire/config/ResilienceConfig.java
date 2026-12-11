package com.example.aihire.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/**
 * Spring Framework 7'nin yerleşik dayanıklılık anotasyonlarını etkinleştirir:
 * <ul>
 *   <li>{@code @Retryable}: geçici hatalarda (429, 500, 503, zaman aşımı) üstel bekleme ile yeniden deneme.
 *       Hangi hataların geçici sayıldığına {@link TransientAiFailurePredicate} karar verir.</li>
 *   <li>{@code @ConcurrencyLimit}: aynı anda en fazla {@code gemini.max-concurrency} AI çağrısı.</li>
 * </ul>
 * Faz 4'teki GeminiService'te kullanım şekli:
 * <pre>
 * &#64;Retryable(predicate = TransientAiFailurePredicate.class, maxRetries = 3,
 *            delay = 2000, multiplier = 2, maxDelay = 8000, jitter = 500)
 * &#64;ConcurrencyLimit(limitString = "${gemini.max-concurrency}")
 * </pre>
 * Not: Bu anotasyonlar Spring proxy'si üzerinden çalışır; aynı sınıf içinden yapılan
 * çağrılarda ({@code this.metot()}) devreye girmez.
 */
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
public class ResilienceConfig {
}
