package com.example.aihire.security;

import com.example.aihire.config.ConfigurationValidator;
import com.example.aihire.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

/**
 * Stateless JWT üretimi ve doğrulaması (HMAC-SHA imzalı).
 * <p>
 * Token içeriği bilerek az tutulur: {@code sub} = kullanıcı id, {@code role}, {@code iss}, {@code iat},
 * {@code exp}, {@code jti}. E-posta gibi kişisel veriler token'a YAZILMAZ (token istemcide okunabilir).
 * Doğrulamada imza, yayıncı ({@code iss}) ve süre kontrol edilir; imzasız ({@code alg=none}) token'lar reddedilir.
 */
@Service
public class JwtService {

    static final String ISSUER = "ai-hire";
    static final String ROLE_CLAIM = "role";

    private static final Logger log = LoggerFactory.getLogger(JwtService.class);

    private final SecretKey signingKey;
    private final Duration expiration;
    private final Clock clock;
    private final JwtParser parser;

    /**
     * Spring'in kullandığı yapıcı. {@link ConfigurationValidator} varsa ÖNCE o oluşturulur; böylece ayarlar
     * hatalıysa başlatma yalnızca JWT sorununu değil, tüm sorunları tek mesajda listeleyerek durur.
     * Dilim testlerinde (@WebMvcTest) doğrulayıcı bağlamda olmayabilir; o durumda atlanır.
     */
    @Autowired
    public JwtService(JwtProperties properties, Clock clock, ObjectProvider<ConfigurationValidator> validator) {
        this(properties, triggerValidation(validator, clock));
    }

    public JwtService(JwtProperties properties, Clock clock) {
        byte[] secret = properties.secret() == null ? new byte[0] : properties.secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < ConfigurationValidator.MIN_JWT_SECRET_BYTES) {
            // ConfigurationValidator da bunu raporlar; burada da kontrol edilir ki zayıf anahtarla asla imza atılmasın
            throw new IllegalStateException("JWT_SECRET en az " + ConfigurationValidator.MIN_JWT_SECRET_BYTES + " bayt olmalı.");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret);
        this.expiration = properties.expiration();
        this.clock = clock;
        this.parser = Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(ISSUER)
                // Test edilebilirlik: süre kontrolü sistem saatine değil enjekte edilen Clock'a göre yapılır
                .clock(() -> Date.from(clock.instant()))
                .build();
    }

    /** Doğrulayıcıyı (varsa) oluşturup çalıştırır, ardından saati aynen döner. */
    private static Clock triggerValidation(ObjectProvider<ConfigurationValidator> validator, Clock clock) {
        validator.getIfAvailable();
        return clock;
    }

    /** Kullanıcı için yeni token üretir. */
    public IssuedToken issue(UserPrincipal user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(expiration);
        String token = Jwts.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(user.id()))
                .claim(ROLE_CLAIM, user.role().name())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * Token'ı doğrular ve içindeki kullanıcı id'sini döner.
     *
     * @return imza, yayıncı ve süre geçerliyse kullanıcı id'si; aksi halde boş
     */
    public Optional<Long> parseUserId(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = parser.parseSignedClaims(token).getPayload();
            return Optional.of(Long.parseLong(claims.getSubject()));
        } catch (JwtException | IllegalArgumentException e) {
            // Token'ın kendisi loglanmaz; yalnızca neden (süresi dolmuş, imza hatalı vb.)
            log.debug("Geçersiz JWT reddedildi: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /**
     * Üretilen token ve bitiş zamanı.
     *
     * @param token     imzalı JWT
     * @param expiresAt geçerliliğin bittiği an
     */
    public record IssuedToken(String token, Instant expiresAt) {

        @Override
        public String toString() {
            return "IssuedToken[token=***, expiresAt=" + expiresAt + "]";
        }
    }
}
