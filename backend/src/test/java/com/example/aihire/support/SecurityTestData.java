package com.example.aihire.support;

import com.example.aihire.config.AiProperties;
import com.example.aihire.config.AppProperties;
import com.example.aihire.config.GeminiProperties;
import com.example.aihire.config.JwtProperties;
import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.projection.UserAuthView;
import com.example.aihire.security.UserPrincipal;

import java.time.Duration;
import java.util.List;

/**
 * Güvenlik ve yapılandırma testleri için hazır nesneler.
 */
public final class SecurityTestData {

    /** Testlere özel, 32 bayttan uzun sahte JWT anahtarı (gerçek bir sır değildir). */
    public static final String TEST_JWT_SECRET = "test-only-jwt-secret-0123456789-abcdefghijklmnop";

    private SecurityTestData() {
    }

    public static UserPrincipal candidate(long id) {
        return new UserPrincipal(id, "aday" + id + "@test.com", "hash", UserRole.CANDIDATE);
    }

    public static UserPrincipal recruiter(long id) {
        return new UserPrincipal(id, "ik" + id + "@test.com", "hash", UserRole.RECRUITER);
    }

    public static JwtProperties jwt(String secret) {
        return new JwtProperties(secret, Duration.ofHours(24));
    }

    /** Tüm alanları geçerli varsayılanlarla dolu AppProperties. */
    public static AppProperties app(Duration ticketTtl) {
        return new AppProperties(
                new AppProperties.Ai("tr"),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Storage("./cv-storage"),
                new AppProperties.Batch(15),
                new AppProperties.Interview(3, Duration.ofMinutes(60)),
                new AppProperties.Sse(ticketTtl, Duration.ofMinutes(30)),
                new AppProperties.RateLimit(true));
    }

    public static GeminiProperties gemini(String apiKey, String model) {
        return new GeminiProperties(
                new GeminiProperties.Api(apiKey, "https://generativelanguage.googleapis.com/v1beta"),
                model,
                new GeminiProperties.Embedding("gemini-embedding-001", 768),
                0.2, Duration.ofSeconds(5), Duration.ofSeconds(60), 4, Duration.ofSeconds(120));
    }

    public static AiProperties ai(boolean mock) {
        return new AiProperties(new AiProperties.Mock(mock));
    }

    /** JWT filtresinin kullanıcıyı bulabilmesi için repository'den dönen kimlik görünümü. */
    public static UserAuthView authView(Long id, String email, UserRole role) {
        return new UserAuthView() {
            public Long getId() { return id; }
            public String getEmail() { return email; }
            public String getPassword() { return "$2a$10$hash"; }
            public UserRole getRole() { return role; }
        };
    }
}
