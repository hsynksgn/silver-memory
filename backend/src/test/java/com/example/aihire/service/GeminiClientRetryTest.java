package com.example.aihire.service;

import com.example.aihire.config.ResilienceConfig;
import com.example.aihire.config.RestClientConfig;
import com.example.aihire.exception.AiDeadlineExceededException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static com.example.aihire.support.SecurityTestData.gemini;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * GeminiClient'ın @Retryable davranışını gerçek Spring proxy'si ile doğrular (Bölüm 6.1):
 * yalnızca 429/500/503'te en fazla 3 kez yeniden dener, 400'de hiç denemez.
 * Bekleme süreleri test için 1 ms'ye indirilir.
 */
class GeminiClientRetryTest {

    private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/m:generateContent";

    private final RestClient.Builder builder = RestClientConfig.geminiRestClientBuilder(gemini("anahtar", "m"));
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ResilienceConfig.class, GeminiClient.class)
            .withBean(RestClient.class, builder::build)
            .withPropertyValues("gemini.retry.delay-ms=1", "gemini.retry.max-delay-ms=2", "gemini.retry.jitter-ms=0");

    @Test
    @DisplayName("503, 429 sonrası başarılı yanıt: 3 deneme, retryCount=2")
    void retriesTransientErrors() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"candidates\":[]}", MediaType.APPLICATION_JSON));

        runner.run(context -> {
            CallStats stats = new CallStats();
            assertThat(context.getBean(GeminiClient.class).generateContent("m", Map.of(), stats)).isNotNull();
            assertThat(stats.attempts()).isEqualTo(3);
            assertThat(stats.retryCount()).isEqualTo(2);
        });
        server.verify();
    }

    @Test
    @DisplayName("400 yeniden denenmez")
    void doesNotRetryPermanentErrors() {
        server.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        runner.run(context -> {
            CallStats stats = new CallStats();
            assertThatThrownBy(() -> context.getBean(GeminiClient.class).generateContent("m", Map.of(), stats))
                    .isInstanceOf(HttpClientErrorException.BadRequest.class);
            assertThat(stats.attempts()).isEqualTo(1);
            assertThat(stats.lastHttpStatus()).isEqualTo(400);
        });
        server.verify();
    }

    @Test
    @DisplayName("Sürekli 500: ilk deneme + 3 yeniden deneme = 4 istek, sonra hata")
    void givesUpAfterMaxRetries() {
        server.expect(ExpectedCount.times(4), requestTo(URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        runner.run(context -> {
            CallStats stats = new CallStats();
            assertThatThrownBy(() -> context.getBean(GeminiClient.class).generateContent("m", Map.of(), stats))
                    .isInstanceOf(HttpServerErrorException.class);
            assertThat(stats.attempts()).isEqualTo(4);
        });
        server.verify();
    }

    @Test
    @DisplayName("Toplam süre sınırı dolunca geçici hatada bile yeni deneme başlamaz")
    void stopsRetryingWhenDeadlineIsShort() {
        server.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        // Sahte saat sırayla: sınırın kurulduğu an, 2. denemenin kontrolü (40 sn sonra; ilk deneme saate bakmaz).
        // 100 sn sınır, deneme başına 65 sn: ikinci deneme (kalan 60 sn) sığmaz.
        Iterator<Long> times = List.of(0L, Duration.ofSeconds(40).toNanos()).iterator();
        AiDeadline deadline = AiDeadline.after(Duration.ofSeconds(100), Duration.ofSeconds(65), times::next);

        runner.run(context -> {
            CallStats stats = new CallStats(deadline);
            assertThatThrownBy(() -> context.getBean(GeminiClient.class).generateContent("m", Map.of(), stats))
                    .isInstanceOf(AiDeadlineExceededException.class);
            assertThat(stats.attempts()).isEqualTo(1);
            assertThat(stats.lastHttpStatus()).isEqualTo(503);
        });
        server.verify();
    }
}
