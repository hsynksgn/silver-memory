package com.example.aihire.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static com.example.aihire.support.SecurityTestData.TEST_JWT_SECRET;
import static com.example.aihire.support.SecurityTestData.ai;
import static com.example.aihire.support.SecurityTestData.app;
import static com.example.aihire.support.SecurityTestData.gemini;
import static com.example.aihire.support.SecurityTestData.jwt;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Açılış doğrulaması (fail-fast) testleri.
 * ApplicationContextRunner ile gerçek property bağlama + başlatma denenir; veritabanı gerekmez.
 */
class ConfigurationValidatorTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfig.class, ConfigurationValidator.class);

    @Test
    @DisplayName("Geçerli ayarlarla (mock mod) uygulama başlar ve property'ler doğru bağlanır")
    void validMockConfigStarts() {
        runner.withPropertyValues("jwt.secret=" + TEST_JWT_SECRET, "jwt.expiration=86400000", "ai.mock.enabled=true",
                        "app.cors.allowed-origins=http://localhost:5173,https://app.example.com")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(JwtProperties.class).expiration()).isEqualTo(Duration.ofHours(24));
                    assertThat(context.getBean(AppProperties.class).cors().allowedOrigins()).hasSize(2);
                    assertThat(context.getBean(AppProperties.class).sse().ticketTtl()).isEqualTo(Duration.ofSeconds(60));
                    assertThat(context.getBean(AppProperties.class).rateLimit().enabled()).isTrue();
                    assertThat(context.getBean(GeminiProperties.class).embedding().dimensions()).isEqualTo(768);
                });
    }

    @Test
    @DisplayName("JWT_SECRET 32 bayttan kısaysa başlatma durur; mesajda sırrın kendisi yer almaz")
    void shortJwtSecretFails() {
        runner.withPropertyValues("jwt.secret=cok-kisa-gizli", "ai.mock.enabled=true")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .hasMessageContaining("JWT_SECRET en az 32 bayt")
                            .message().doesNotContain("cok-kisa-gizli");
                });
    }

    @Test
    @DisplayName("Mock kapalıyken GEMINI_API_KEY ve GEMINI_MODEL zorunlu")
    void geminiKeyRequiredWhenNotMock() {
        runner.withPropertyValues("jwt.secret=" + TEST_JWT_SECRET, "ai.mock.enabled=false")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .hasMessageContaining("GEMINI_API_KEY")
                            .hasMessageContaining("GEMINI_MODEL");
                });
        runner.withPropertyValues("jwt.secret=" + TEST_JWT_SECRET, "ai.mock.enabled=false",
                        "gemini.api.key=test-anahtar", "gemini.model=test-model")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    @DisplayName("JwtService doğrulayıcıdan önce oluşturulmaz: kısa sır + eksik Gemini anahtarı birlikte raporlanır")
    void validatorRunsBeforeJwtService() {
        new ApplicationContextRunner()
                .withUserConfiguration(PropertiesConfig.class, ClockConfig.class, com.example.aihire.security.JwtService.class,
                        ConfigurationValidator.class)
                .withPropertyValues("jwt.secret=kisa", "ai.mock.enabled=false")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .hasMessageContaining("JWT_SECRET")
                            .hasMessageContaining("GEMINI_API_KEY");
                });
    }

    @Test
    @DisplayName("Tüm hatalar tek seferde listelenir; embedding boyutu, CORS '*' ve süreler kontrol edilir")
    void collectsAllErrors() {
        AppProperties badApp = new AppProperties(
                new AppProperties.Ai("tr"), new AppProperties.Cors(java.util.List.of("*")),
                new AppProperties.Storage("./cv"), new AppProperties.Batch(0),
                new AppProperties.Interview(3, Duration.ofMinutes(60)),
                new AppProperties.Sse(Duration.ZERO, Duration.ofMinutes(30)), new AppProperties.RateLimit(true));
        GeminiProperties badGemini = new GeminiProperties(
                new GeminiProperties.Api("anahtar", "https://x"), "model",
                new GeminiProperties.Embedding("e", 1536), 0.2, Duration.ofSeconds(5), Duration.ofSeconds(60), 4,
                Duration.ofSeconds(30));

        assertThat(ConfigurationValidator.validate(jwt(null), badGemini, ai(false), badApp))
                .hasSize(6)
                .anyMatch(e -> e.contains("JWT_SECRET"))
                .anyMatch(e -> e.contains("gemini.sync-deadline"))
                .anyMatch(e -> e.contains("dimensions 768"))
                .anyMatch(e -> e.contains("'*'"))
                .anyMatch(e -> e.contains("max-files"))
                .anyMatch(e -> e.contains("ticket-ttl"));
        assertThat(ConfigurationValidator.validate(jwt(TEST_JWT_SECRET), gemini("k", "m"), ai(false), app(Duration.ofSeconds(60))))
                .isEmpty();
    }

    @Test
    @DisplayName("Ayar kayıtlarının toString'i sırları maskeler")
    void toStringMasksSecrets() {
        assertThat(jwt(TEST_JWT_SECRET).toString()).doesNotContain(TEST_JWT_SECRET);
        assertThat(gemini("gizli-api-anahtari", "m").toString()).doesNotContain("gizli-api-anahtari");
    }
}
