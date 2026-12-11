package com.example.aihire.security;

import com.example.aihire.support.MutableClock;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static com.example.aihire.support.SecurityTestData.TEST_JWT_SECRET;
import static com.example.aihire.support.SecurityTestData.candidate;
import static com.example.aihire.support.SecurityTestData.jwt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * JwtService birim testleri: üretim, doğrulama, süre dolumu ve sahte token'ların reddi.
 */
class JwtServiceTest {

    private static final Instant START = Instant.parse("2026-12-08T10:00:00Z");

    private MutableClock clock;
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(START);
        jwtService = new JwtService(jwt(TEST_JWT_SECRET), clock);
    }

    @Test
    @DisplayName("Üretilen token doğrulanır ve kullanıcı id'si geri okunur")
    void roundTrip() {
        JwtService.IssuedToken issued = jwtService.issue(candidate(42));

        assertThat(issued.expiresAt()).isEqualTo(START.plus(Duration.ofHours(24)));
        assertThat(jwtService.parseUserId(issued.token())).contains(42L);
    }

    @Test
    @DisplayName("Token'a e-posta gibi kişisel veri yazılmaz")
    void tokenHasNoEmail() {
        String token = jwtService.issue(candidate(42)).token();
        String payload = new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);

        assertThat(payload).doesNotContain("@test.com").contains("\"role\":\"CANDIDATE\"");
    }

    @Test
    @DisplayName("Süresi dolmuş token reddedilir")
    void expiredTokenRejected() {
        String token = jwtService.issue(candidate(1)).token();
        clock.advance(Duration.ofHours(24).plusSeconds(1));

        assertThat(jwtService.parseUserId(token)).isEmpty();
    }

    @Test
    @DisplayName("İmzası değiştirilmiş token reddedilir")
    void tamperedTokenRejected() {
        String token = jwtService.issue(candidate(1)).token();
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");

        assertThat(jwtService.parseUserId(tampered)).isEmpty();
    }

    @Test
    @DisplayName("Başka anahtarla imzalanmış token reddedilir")
    void otherKeyRejected() {
        JwtService other = new JwtService(jwt("baska-bir-gizli-anahtar-0123456789-abcdefghijk"), clock);
        String foreign = other.issue(candidate(1)).token();

        assertThat(jwtService.parseUserId(foreign)).isEmpty();
    }

    @Test
    @DisplayName("İmzasız (alg=none) ve farklı yayıncılı token'lar reddedilir")
    void unsignedAndWrongIssuerRejected() {
        String unsigned = Jwts.builder().subject("1").issuer(JwtService.ISSUER)
                .expiration(Date.from(START.plusSeconds(60))).compact();
        String wrongIssuer = Jwts.builder().subject("1").issuer("baskasi")
                .expiration(Date.from(START.plusSeconds(60)))
                .signWith(Keys.hmacShaKeyFor(TEST_JWT_SECRET.getBytes(StandardCharsets.UTF_8))).compact();

        assertThat(jwtService.parseUserId(unsigned)).isEmpty();
        assertThat(jwtService.parseUserId(wrongIssuer)).isEmpty();
    }

    @Test
    @DisplayName("Bozuk, boş veya null token hata fırlatmadan reddedilir")
    void garbageRejected() {
        assertThat(jwtService.parseUserId("bu.bir.token.degil")).isEmpty();
        assertThat(jwtService.parseUserId("")).isEmpty();
        assertThat(jwtService.parseUserId(null)).isEmpty();
    }

    @Test
    @DisplayName("32 bayttan kısa anahtarla servis oluşturulamaz")
    void weakSecretRejected() {
        assertThatThrownBy(() -> new JwtService(jwt("kisa-anahtar"), clock))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bayt");
        assertThatThrownBy(() -> new JwtService(jwt(null), clock))
                .isInstanceOf(IllegalStateException.class);
    }
}
