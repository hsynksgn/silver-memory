package com.example.aihire.security;

import com.example.aihire.config.ClockConfig;
import com.example.aihire.config.PropertiesConfig;
import com.example.aihire.config.RateLimitConfig;
import com.example.aihire.config.SecurityConfig;
import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

import static com.example.aihire.security.CustomUserDetailsServiceTest.view;
import static com.example.aihire.support.SecurityTestData.TEST_JWT_SECRET;
import static com.example.aihire.support.SecurityTestData.candidate;
import static com.example.aihire.support.SecurityTestData.recruiter;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Güvenlik zincirinin uçtan uca davranışı (@WebMvcTest + gerçek SecurityConfig).
 * <p>
 * Gerçek controller'lar Faz 4'te yazılacağı için aşağıdaki "probe" controller gerçek uç adreslerini taklit eder.
 * Probe yalnızca "security-probe" profilinde etkindir; böylece ileride başka testlerin bağlamına karışıp
 * gerçek controller'larla adres çakışması yaratmaz.
 */
@WebMvcTest(controllers = SecurityConfigTest.ProbeController.class)
@Import({SecurityConfig.class, PropertiesConfig.class, RateLimitConfig.class, ClockConfig.class,
        JwtService.class, CustomUserDetailsService.class, SecurityConfigTest.ProbeController.class})
@ActiveProfiles("security-probe")
@TestPropertySource(properties = {
        "jwt.secret=" + TEST_JWT_SECRET,
        "app.cors.allowed-origins=http://localhost:5173"
})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        when(userRepository.findAuthById(1L)).thenReturn(Optional.of(view(1L, "aday@test.com", UserRole.CANDIDATE)));
        when(userRepository.findAuthById(2L)).thenReturn(Optional.of(view(2L, "ik@test.com", UserRole.RECRUITER)));
        when(userRepository.findAuthById(3L)).thenReturn(Optional.empty()); // silinmiş hesap
    }

    // ---------------- Kimlik doğrulama (401) ----------------

    @Test
    @DisplayName("Herkese açık uçlar token olmadan çalışır")
    void publicEndpoints() throws Exception {
        mockMvc.perform(get("/api/jobs")).andExpect(status().isOk());
        mockMvc.perform(get("/api/jobs/5")).andExpect(status().isOk());
        mockMvc.perform(get("/api/sse/subscribe").param("ticket", "x")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("Token yoksa korumalı uç 401 ve standart ErrorResponse döner")
    void missingToken() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/probe/me")));
        // /api/jobs/* herkese açık olsa da kişisel uçlar korumalıdır
        expectUnauthorized(mockMvc.perform(get("/api/jobs/mine")));
        expectUnauthorized(mockMvc.perform(get("/api/jobs/5/stats")));
    }

    @Test
    @DisplayName("Geçersiz token, Bearer olmayan şema ve silinmiş kullanıcının token'ı 401")
    void invalidTokens() throws Exception {
        expectUnauthorized(mockMvc.perform(get("/api/probe/me").header("Authorization", "Bearer bozuk.token.degeri")));
        expectUnauthorized(mockMvc.perform(get("/api/probe/me").header("Authorization", "Basic dXNlcjpwYXNz")));
        String deletedUserToken = jwtService.issue(candidate(3L)).token();
        expectUnauthorized(mockMvc.perform(get("/api/probe/me").header("Authorization", "Bearer " + deletedUserToken)));
    }

    @Test
    @DisplayName("Geçerli token ile kullanıcı kimliği controller'a ulaşır; oturum çerezi oluşmaz")
    void validToken() throws Exception {
        mockMvc.perform(get("/api/probe/me").header("Authorization", bearer(candidate(1L))))
                .andExpect(status().isOk())
                .andExpect(content().string("1:CANDIDATE"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    // ---------------- Yetkilendirme (403) ----------------

    @Test
    @DisplayName("Rol yetersizse @PreAuthorize 403 ACCESS_DENIED döner; doğru rol erişir")
    void roleCheck() throws Exception {
        mockMvc.perform(get("/api/probe/recruiter-only").header("Authorization", bearer(candidate(1L))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.path").value("/api/probe/recruiter-only"));
        mockMvc.perform(get("/api/probe/recruiter-only").header("Authorization", bearer(recruiter(2L))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Rol veritabanından okunur: token'daki rol iddiası yetki vermez")
    void roleComesFromDatabase() throws Exception {
        // Kullanıcı 1 veritabanında aday; token RECRUITER rolüyle üretilse bile İK ucu kapalıdır
        mockMvc.perform(get("/api/probe/recruiter-only").header("Authorization", bearer(recruiter(1L))))
                .andExpect(status().isForbidden());
    }

    // ---------------- CORS ----------------

    @Test
    @DisplayName("CORS: izinli adresin preflight'ı kabul edilir, diğer adresler reddedilir")
    void cors() throws Exception {
        mockMvc.perform(options("/api/probe/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mockMvc.perform(options("/api/probe/me")
                        .header("Origin", "https://kotu-site.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    // ---------------- Rate limit (429) ----------------

    @Test
    @DisplayName("Login: dakikada 10 istekten sonra 429 + Retry-After")
    void loginRateLimit() throws Exception {
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/auth/login")).andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/auth/login"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
    }

    // ---------------- Yardımcılar ----------------

    private String bearer(UserPrincipal user) {
        return "Bearer " + jwtService.issue(user).token();
    }

    private static void expectUnauthorized(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string("Content-Type", containsString("application/json")))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Bu işlem için giriş yapmalısınız."));
    }

    /** Gerçek uç adreslerini taklit eden test controller'ı. */
    @RestController
    @Profile("security-probe")
    static class ProbeController {

        @GetMapping("/api/probe/me")
        String me(@AuthenticationPrincipal UserPrincipal user) {
            return user.id() + ":" + user.role();
        }

        @GetMapping("/api/probe/recruiter-only")
        @PreAuthorize("hasRole('RECRUITER')")
        String recruiterOnly() {
            return "ok";
        }

        @GetMapping({"/api/jobs", "/api/jobs/{id}", "/api/jobs/mine", "/api/jobs/{id}/stats"})
        String jobs() {
            return "jobs";
        }

        @GetMapping("/api/sse/subscribe")
        String subscribe() {
            return "sse";
        }

        @PostMapping("/api/auth/login")
        String login() {
            return "login";
        }
    }
}
