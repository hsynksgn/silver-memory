package com.example.aihire.service;

import com.example.aihire.config.RestClientConfig;
import com.example.aihire.enums.AiOperation;
import com.example.aihire.exception.AiResponseValidationException;
import com.example.aihire.support.AiTestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Collections;

import static com.example.aihire.support.SecurityTestData.ai;
import static com.example.aihire.support.SecurityTestData.gemini;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * EmbeddingService testleri: deterministik mock vektör, normalizasyon, kırpma ve gerçek API isteğinin biçimi.
 */
class EmbeddingServiceTest {

    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta";

    private final AiCallLogger callLogger = mock(AiCallLogger.class);

    @Test
    @DisplayName("Mock vektör: aynı metin aynı vektör, 768 boyut, birim uzunluk")
    void mockIsDeterministicAndNormalized() {
        EmbeddingService service = new EmbeddingService(null, callLogger, gemini("", ""), ai(true));

        float[] first = service.embedDocument("Java Spring Boot PostgreSQL");
        float[] second = service.embedDocument("Java Spring Boot PostgreSQL");

        assertThat(first).hasSize(768).containsExactly(second);
        assertThat(norm(first)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-5));
    }

    @Test
    @DisplayName("Mock vektör: ortak kelimesi çok olan metinler daha yakındır")
    void mockSimilarityIsMeaningful() {
        float[] job = EmbeddingService.mockEmbedding(EmbeddingService.jobText(AiTestData.javaJob()));
        float[] javaCv = EmbeddingService.mockEmbedding("Java Spring Boot PostgreSQL Docker ile backend geliştirme");
        float[] designCv = EmbeddingService.mockEmbedding("Photoshop Illustrator Figma ile arayüz ve logo tasarımı");

        assertThat(cosine(job, javaCv)).isGreaterThan(cosine(job, designCv) + 0.1);
    }

    @Test
    @DisplayName("Uzun metin 8000 karaktere kırpılır; boş metin reddedilir")
    void truncationAndBlank() {
        EmbeddingService service = new EmbeddingService(null, callLogger, gemini("", ""), ai(true));

        assertThat(EmbeddingService.truncate("x".repeat(9_000))).hasSize(EmbeddingService.MAX_CHARS);
        assertThatThrownBy(() -> service.embedQuery("  ")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Gerçek mod: görev tipi ve 768 boyut istenir, yanıt normalize edilir, çağrı loglanır")
    void realCall() {
        RestClient.Builder builder = RestClientConfig.geminiRestClientBuilder(gemini("anahtar", "model"));
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE + "/models/gemini-embedding-001:embedContent"))
                .andExpect(jsonPath("$.taskType").value("RETRIEVAL_QUERY"))
                .andExpect(jsonPath("$.outputDimensionality").value(768))
                .andExpect(jsonPath("$.model").value("models/gemini-embedding-001"))
                .andRespond(withSuccess("{\"embedding\":{\"values\":" + vectorJson(2.0f) + "}}", MediaType.APPLICATION_JSON));
        EmbeddingService service = new EmbeddingService(new GeminiClient(builder.build()), callLogger, gemini("anahtar", "model"), ai(false));

        float[] vector = service.embedQuery("Java geliştirici");

        assertThat(norm(vector)).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-5));
        verify(callLogger).record(eq(AiOperation.EMBEDDING), eq("gemini-embedding-001"), isNull(), isNull(), anyLong(), eq(true), any());
        server.verify();
    }

    @Test
    @DisplayName("Gerçek mod: yanlış boyutlu yanıt reddedilir ve başarısız olarak loglanır")
    void wrongDimension() {
        RestClient.Builder builder = RestClientConfig.geminiRestClientBuilder(gemini("anahtar", "model"));
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(BASE + "/models/gemini-embedding-001:embedContent"))
                .andRespond(withSuccess("{\"embedding\":{\"values\":[0.1,0.2]}}", MediaType.APPLICATION_JSON));
        EmbeddingService service = new EmbeddingService(new GeminiClient(builder.build()), callLogger, gemini("anahtar", "model"), ai(false));

        assertThatThrownBy(() -> service.embedDocument("metin")).isInstanceOf(AiResponseValidationException.class);
        verify(callLogger).record(eq(AiOperation.EMBEDDING), any(), any(), any(), anyLong(), eq(false), any());
    }

    private static String vectorJson(float value) {
        return "[" + String.join(",", Collections.nCopies(768, String.valueOf(value))) + "]";
    }

    private static double norm(float[] v) {
        double sum = 0;
        for (float x : v) {
            sum += x * x;
        }
        return Math.sqrt(sum);
    }

    private static double cosine(float[] a, float[] b) {
        double dot = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot / (norm(a) * norm(b));
    }
}
