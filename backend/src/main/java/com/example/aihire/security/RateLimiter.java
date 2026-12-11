package com.example.aihire.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Bucket4j (token bucket) ile kural ve anahtar (IP / kullanıcı) bazında istek sayar.
 * <p>
 * Her kural için ayrı bir Caffeine deposu vardır; bucket'lar kuralın süresi boyunca hiç
 * kullanılmazsa silinir. Silinen bir bucket zaten tamamen dolmuş olacağı için bu, limiti
 * gevşetmez ama belleği sınırlı tutar. Depo bellek içidir (tek instance tasarımı).
 * <p>
 * Dolum "greedy" yapılır: 10/dakika kuralı her 6 saniyede bir hak geri verir; böylece dakika
 * sınırında 2 katı istek atılabilen "sabit pencere" açığı oluşmaz.
 */
public class RateLimiter {

    /** Bir kuraldaki en fazla farklı anahtar (IP/kullanıcı) sayısı; bellek koruması. */
    private static final long MAX_KEYS_PER_RULE = 100_000;

    private final List<RateLimitRule> rules;
    private final Map<RateLimitRule, Cache<String, Bucket>> buckets = new LinkedHashMap<>();

    public RateLimiter(List<RateLimitRule> rules) {
        this.rules = List.copyOf(rules);
        for (RateLimitRule rule : this.rules) {
            buckets.put(rule, Caffeine.newBuilder()
                    .expireAfterAccess(rule.period())
                    .maximumSize(MAX_KEYS_PER_RULE)
                    .build());
        }
    }

    /** İsteğe uyan ilk kuralı bulur. */
    public Optional<RateLimitRule> findRule(String httpMethod, String path) {
        return rules.stream().filter(rule -> rule.matches(httpMethod, path)).findFirst();
    }

    /**
     * Anahtar için bir hak tüketmeyi dener.
     *
     * @return 0: istek kabul edildi; &gt;0: limit aşıldı, kaç saniye sonra tekrar denenebileceği
     */
    public long tryConsume(RateLimitRule rule, String key) {
        Cache<String, Bucket> store = buckets.get(rule);
        if (store == null) {
            throw new IllegalArgumentException("Bilinmeyen rate limit kuralı: " + rule);
        }
        Bucket bucket = store.get(key, k -> newBucket(rule));
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            return 0;
        }
        // Yukarı yuvarlanır: 0.3 sn beklemek gerekiyorsa istemciye 1 sn denir
        long seconds = TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill() + 999_999_999L);
        return Math.max(1, seconds);
    }

    public List<RateLimitRule> rules() {
        return rules;
    }

    private static Bucket newBucket(RateLimitRule rule) {
        return Bucket.builder()
                .addLimit(limit -> limit.capacity(rule.capacity()).refillGreedy(rule.capacity(), rule.period()))
                .build();
    }
}
