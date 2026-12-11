package com.example.aihire.security;

import com.example.aihire.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Pahalı veya kötüye kullanıma açık uçlara istek sınırı uygular (Bucket4j).
 * <p>
 * Güvenlik zincirinde JWT filtresinden SONRA çalışır; böylece kullanıcı bazlı kurallarda
 * oturum açmış kullanıcının id'si bilinir. Kimliği doğrulanmamış bir istek kullanıcı bazlı
 * bir uca gelirse sayılmaz; zaten yetkilendirme adımında 401 ile reddedilir.
 * <p>
 * Limit aşıldığında {@code 429 Too Many Requests}, {@code Retry-After} header'ı ve standart
 * ErrorResponse ({@code code = RATE_LIMIT_EXCEEDED}) döner.
 * <p>
 * IP adresi {@code request.getRemoteAddr()}'dan alınır. Nginx arkasında gerçek istemci IP'sini
 * {@code server.forward-headers-strategy=native} (Tomcat RemoteIpValve) yerleştirir; o da yalnızca iç ağdaki
 * proxy'den gelen {@code X-Forwarded-For}'a güvenir. Header burada doğrudan okunmaz (istemci uydurabilirdi).
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final RateLimiter rateLimiter;
    private final SecurityErrorWriter errorWriter;
    private final boolean enabled;

    public RateLimitFilter(RateLimiter rateLimiter, SecurityErrorWriter errorWriter, boolean enabled) {
        this.rateLimiter = rateLimiter;
        this.errorWriter = errorWriter;
        this.enabled = enabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        Optional<RateLimitRule> rule = rateLimiter.findRule(request.getMethod(), path);
        if (rule.isPresent()) {
            String key = resolveKey(rule.get(), request);
            if (key != null) {
                long retryAfterSeconds = rateLimiter.tryConsume(rule.get(), key);
                if (retryAfterSeconds > 0) {
                    // Anahtar (IP / kullanıcı id) loga yazılmaz; kural adı yeterli
                    log.info("Rate limit aşıldı: kural={}", rule.get().name());
                    response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
                    errorWriter.write(request, response, ErrorCode.RATE_LIMIT_EXCEEDED);
                    return;
                }
            }
        }
        chain.doFilter(request, response);
    }

    /** Kuralın tipine göre sayaç anahtarı; kullanıcı bazlı kuralda oturum yoksa null (sayılmaz). */
    private static String resolveKey(RateLimitRule rule, HttpServletRequest request) {
        return switch (rule.keyType()) {
            case IP -> "ip:" + request.getRemoteAddr();
            case USER -> {
                Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                yield (auth != null && auth.getPrincipal() instanceof UserPrincipal user) ? "user:" + user.id() : null;
            }
        };
    }
}
