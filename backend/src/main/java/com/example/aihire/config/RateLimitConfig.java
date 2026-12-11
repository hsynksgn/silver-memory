package com.example.aihire.config;

import com.example.aihire.security.RateLimitRule;
import com.example.aihire.security.RateLimitRule.KeyType;
import com.example.aihire.security.RateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import java.time.Duration;
import java.util.List;

/**
 * Rate limit kuralları (spesifikasyon Bölüm 6.10).
 * <pre>
 * | Uç                                     | Limit       | Anahtar   |
 * |----------------------------------------|-------------|-----------|
 * | POST /api/auth/login, /register        | 10 / dakika | IP        |
 * | POST /api/applications/quick-analyze   | 10 / saat   | Kullanıcı |
 * | POST /api/applications/apply           | 20 / gün    | Kullanıcı |
 * | POST /api/applications/batch-upload    | 10 / saat   | Kullanıcı |
 * | POST /api/interviews/start/*           | 5 / gün     | Kullanıcı |
 * | POST /api/interviews/{id}/answer       | 60 / saat   | Kullanıcı |
 * | POST /api/users/me/cv                  | 10 / gün    | Kullanıcı |
 * </pre>
 * Login ve register ayrı sayaçlara sahiptir (biri diğerinin kotasını tüketmez).
 */
@Configuration(proxyBeanMethods = false)
public class RateLimitConfig {

    private static final Duration MINUTE = Duration.ofMinutes(1);
    private static final Duration HOUR = Duration.ofHours(1);
    private static final Duration DAY = Duration.ofDays(1);

    /** Varsayılan kural listesi; testlerde de aynısı kullanılır. */
    public static List<RateLimitRule> defaultRules() {
        return List.of(
                RateLimitRule.of("login", HttpMethod.POST, "/api/auth/login", 10, MINUTE, KeyType.IP),
                RateLimitRule.of("register", HttpMethod.POST, "/api/auth/register", 10, MINUTE, KeyType.IP),
                RateLimitRule.of("quick-analyze", HttpMethod.POST, "/api/applications/quick-analyze", 10, HOUR, KeyType.USER),
                RateLimitRule.of("apply", HttpMethod.POST, "/api/applications/apply", 20, DAY, KeyType.USER),
                RateLimitRule.of("batch-upload", HttpMethod.POST, "/api/applications/batch-upload", 10, HOUR, KeyType.USER),
                RateLimitRule.of("interview-start", HttpMethod.POST, "/api/interviews/start/*", 5, DAY, KeyType.USER),
                RateLimitRule.of("interview-answer", HttpMethod.POST, "/api/interviews/*/answer", 60, HOUR, KeyType.USER),
                RateLimitRule.of("profile-cv", HttpMethod.POST, "/api/users/me/cv", 10, DAY, KeyType.USER));
    }

    @Bean
    public RateLimiter rateLimiter() {
        return new RateLimiter(defaultRules());
    }
}
