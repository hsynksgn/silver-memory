package com.example.aihire.security;

import com.example.aihire.config.RateLimitConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

import static com.example.aihire.support.SecurityTestData.candidate;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * RateLimitFilter birim testleri: kural eşleşmesi, IP/kullanıcı anahtarı ve 429 yanıtı.
 */
class RateLimitFilterTest {

    private RateLimitFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RateLimitFilter(new RateLimiter(RateLimitConfig.defaultRules()),
                new SecurityErrorWriter(JsonMapper.builder().build()), true);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Login: IP başına dakikada 10 istek; 11. istek 429 + Retry-After + standart gövde")
    void loginLimitedPerIp() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(call("POST", "/api/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse blocked = call("POST", "/api/auth/login", "10.0.0.1");

        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(blocked.getHeader("Retry-After"))).isBetween(1L, 60L);
        assertThat(blocked.getContentAsString())
                .contains("\"code\":\"RATE_LIMIT_EXCEEDED\"")
                .contains("\"path\":\"/api/auth/login\"");
        // Başka bir IP etkilenmez, register ayrı sayaçtır
        assertThat(call("POST", "/api/auth/login", "10.0.0.2").getStatus()).isEqualTo(200);
        assertThat(call("POST", "/api/auth/register", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("CV kontrolü: kullanıcı başına saatte 10; 11. istek 429")
    void cvCheckLimitedPerUser() throws Exception {
        authenticateAs(1L);
        for (int i = 0; i < 10; i++) {
            assertThat(call("POST", "/api/applications/cv-check", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        assertThat(call("POST", "/api/applications/cv-check", "10.0.0.1").getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("Mülakat başlatma: kullanıcı başına günde 5; kullanıcılar birbirini etkilemez")
    void interviewStartLimitedPerUser() throws Exception {
        authenticateAs(1L);
        for (int i = 0; i < 5; i++) {
            assertThat(call("POST", "/api/interviews/start/" + i, "10.0.0.1").getStatus()).isEqualTo(200);
        }
        assertThat(call("POST", "/api/interviews/start/99", "10.0.0.1").getStatus()).isEqualTo(429);

        authenticateAs(2L);
        assertThat(call("POST", "/api/interviews/start/99", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("Kullanıcı bazlı kuralda oturum yoksa sayılmaz (401'i yetkilendirme verir)")
    void anonymousNotCountedForUserRules() throws Exception {
        for (int i = 0; i < 30; i++) {
            assertThat(call("POST", "/api/applications/cv-check", "10.0.0.1").getStatus()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("Kurala uymayan yol veya metot sınırlanmaz")
    void unmatchedRequestsPass() throws Exception {
        for (int i = 0; i < 30; i++) {
            assertThat(call("GET", "/api/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
            assertThat(call("POST", "/api/jobs", "10.0.0.1").getStatus()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("Devre dışı bırakılınca hiçbir istek sınırlanmaz")
    void disabled() throws Exception {
        filter = new RateLimitFilter(new RateLimiter(RateLimitConfig.defaultRules()),
                new SecurityErrorWriter(JsonMapper.builder().build()), false);
        for (int i = 0; i < 15; i++) {
            assertThat(call("POST", "/api/auth/login", "10.0.0.1").getStatus()).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("Yüzde kodlu veya ;parametreli yol yazımıyla limit atlatılamaz (aynı sayaç kullanılır)")
    void encodedPathCannotBypass() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(call("POST", "/api/auth/login", "10.0.0.9").getStatus()).isEqualTo(200);
        }
        for (int i = 0; i < 5; i++) {
            // "%6C" = "l" ve ";x=1" matris parametresi: Spring MVC bunları /api/auth/login ucuna yönlendirir
            assertThat(call("POST", i % 2 == 0 ? "/api/auth/%6Cogin" : "/api/auth/login;x=1", "10.0.0.9").getStatus()).isEqualTo(200);
        }
        assertThat(call("POST", "/api/auth/%6Cogin", "10.0.0.9").getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("Kural kalıpları beklenen yollarla eşleşir")
    void patterns() {
        RateLimiter limiter = new RateLimiter(RateLimitConfig.defaultRules());

        assertThat(limiter.findRule("POST", "/api/interviews/12/answer")).map(RateLimitRule::name).contains("interview-answer");
        assertThat(limiter.findRule("POST", "/api/users/me/cv")).map(RateLimitRule::name).contains("profile-cv");
        assertThat(limiter.findRule("POST", "/api/interviews/12/answer/extra")).isEmpty();
        assertThat(limiter.findRule("PATCH", "/api/interviews/12/share")).isEmpty();
    }

    private MockHttpServletResponse call(String method, String uri, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private static void authenticateAs(long userId) {
        UserPrincipal user = candidate(userId);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
    }
}
