package com.example.aihire.service;

import com.example.aihire.support.TestPdfs;
import com.example.aihire.dto.response.CvCheckAiResult;
import com.example.aihire.config.GeminiProperties;
import com.example.aihire.config.RestClientConfig;
import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.enums.AiOperation;
import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.exception.AiResponseValidationException;
import com.example.aihire.exception.ExternalAiException;
import com.example.aihire.support.AiTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;

import static com.example.aihire.support.SecurityTestData.ai;
import static com.example.aihire.support.SecurityTestData.app;
import static com.example.aihire.support.SecurityTestData.gemini;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * GeminiService testleri: istek biçimi (structured output), yanıt ayrıştırma, doğrulama tekrarı,
 * hata dönüştürme ve çağrı kaydı. HTTP katmanı MockRestServiceServer ile taklit edilir;
 * yeniden deneme proxy'si burada yoktur (o, GeminiClientRetryTest'te test edilir).
 */
class GeminiServiceTest {

    private static final String URL = "https://generativelanguage.googleapis.com/v1beta/models/test-model:generateContent";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final AiCallLogger callLogger = mock(AiCallLogger.class);
    private MockRestServiceServer server;
    private GeminiService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClientConfig.geminiRestClientBuilder(gemini("anahtar", "test-model"));
        server = MockRestServiceServer.bindTo(builder).build();
        service = new GeminiService(new GeminiClient(builder.build()), new PromptBuilder(app(Duration.ofSeconds(60))),
                new AiResponseValidator(), callLogger, new MockAiResponder(), gemini("anahtar", "test-model"),
                ai(false), jsonMapper);
    }

    @Test
    @DisplayName("İstek: system instruction, JSON yanıt tipi, şema ve sıcaklık gönderilir; yanıt ayrıştırılır ve loglanır")
    void analyzeSuccess() {
        server.expect(requestTo(URL))
                .andExpect(header("x-goog-api-key", "anahtar"))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text").exists())
                .andExpect(jsonPath("$.contents[0].parts[0].text").value(org.hamcrest.Matchers.containsString("<cv>")))
                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                .andExpect(jsonPath("$.generationConfig.temperature").value(0.2))
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.careerRoadmap.minItems").value(4))
                .andRespond(withSuccess(geminiResponse(AiTestData.validAnalysis(72)), MediaType.APPLICATION_JSON));

        AiAnalysisResult result = service.analyze("cv metni", AiTestData.javaJob(), AiOperation.CV_ANALYSIS);

        assertThat(result.matchScore()).isEqualTo(72);
        assertThat(result.careerRoadmap()).hasSize(4);
        verify(callLogger).record(eq(AiOperation.CV_ANALYSIS), eq("test-model"), eq(120), eq(80), anyLong(), eq(true), any());
        server.verify();
    }

    @Test
    @DisplayName("Geçersiz yanıt (3 hafta) bir kez tekrarlanır; ikinci geçerli yanıt kabul edilir")
    void retriesOnceOnInvalid() {
        AiAnalysisResult valid = AiTestData.validAnalysis(60);
        AiAnalysisResult invalid = new AiAnalysisResult(valid.candidateName(), 60, valid.scoreRationale(), valid.matchedSkills(),
                valid.strengths(), valid.missingSkills(), valid.summary(), valid.careerRoadmap().subList(0, 3),
                valid.projectVerificationQuestions());
        server.expect(requestTo(URL)).andRespond(withSuccess(geminiResponse(invalid), MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andRespond(withSuccess(geminiResponse(valid), MediaType.APPLICATION_JSON));

        assertThat(service.analyze("cv", AiTestData.javaJob(), AiOperation.CV_ANALYSIS).careerRoadmap()).hasSize(4);
        // Doğrulamadan geçemeyen ilk yanıt başarısız, ikincisi başarılı kaydedilir
        verify(callLogger).record(any(), any(), any(), any(), anyLong(), eq(false), any());
        verify(callLogger).record(any(), any(), any(), any(), anyLong(), eq(true), any());
        server.verify();
    }

    @Test
    @DisplayName("İki kez bozuk JSON → AiResponseValidationException (yanıt içeriği mesaja sızmaz)")
    void failsAfterSecondInvalid() {
        server.expect(ExpectedCount.times(2), requestTo(URL))
                .andRespond(withSuccess(wrapText("gizli içerik {bozuk"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.analyze("cv", AiTestData.javaJob(), AiOperation.CV_ANALYSIS))
                .isInstanceOf(AiResponseValidationException.class)
                .message().doesNotContain("gizli içerik");
        // HTTP 200 geldi ama yanıt kullanılamadı → başarısız sayılır (geçersiz yanıt oranı izlenebilsin)
        verify(callLogger, times(2)).record(any(), any(), any(), any(), anyLong(), eq(false),
                org.mockito.ArgumentMatchers.argThat(stats -> Integer.valueOf(200).equals(stats.lastHttpStatus())));
    }

    @Test
    @DisplayName("```json``` bloğu içindeki yanıt da ayrıştırılır")
    void codeFence() throws Exception {
        String fenced = "```json\n" + jsonMapper.writeValueAsString(AiTestData.validAnalysis(55)) + "\n```";
        server.expect(requestTo(URL)).andRespond(withSuccess(wrapText(fenced), MediaType.APPLICATION_JSON));

        assertThat(service.analyze("cv", AiTestData.javaJob(), AiOperation.QUICK_ANALYSIS).matchScore()).isEqualTo(55);
    }

    @Test
    @DisplayName("HTTP 400 kalıcı hata: temporary=false, 502; 503 geçici hata: temporary=true; başarısız olarak loglanır")
    void httpErrors() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST).body("{\"error\":\"gizli\"}"));
        assertThatThrownBy(() -> service.analyze("cv", AiTestData.javaJob(), AiOperation.CV_ANALYSIS))
                .isInstanceOfSatisfying(ExternalAiException.class, e -> {
                    assertThat(e.isTemporary()).isFalse();
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getMessage()).contains("HTTP 400").doesNotContain("gizli");
                });

        server.reset();
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> service.analyze("cv", AiTestData.javaJob(), AiOperation.CV_ANALYSIS))
                .isInstanceOfSatisfying(ExternalAiException.class, e -> assertThat(e.isTemporary()).isTrue());
        verify(callLogger, times(2)).record(any(), any(), any(), any(), anyLong(), eq(false), any());
    }

    @Test
    @DisplayName("Güvenlik filtresine takılan yanıt kalıcı hata olarak döner")
    void blockedContent() {
        server.expect(requestTo(URL)).andRespond(withSuccess(
                "{\"candidates\":[{\"finishReason\":\"SAFETY\"}]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.analyze("cv", AiTestData.javaJob(), AiOperation.CV_ANALYSIS))
                .isInstanceOfSatisfying(ExternalAiException.class, e -> assertThat(e.isTemporary()).isFalse());
    }

    @Test
    @DisplayName("Mock modda dış çağrı yapılmaz ve loglanmaz; model adı 'mock'")
    void mockMode() {
        GeminiService mockService = new GeminiService(null, new PromptBuilder(app(Duration.ofSeconds(60))),
                new AiResponseValidator(), callLogger, new MockAiResponder(), gemini("", ""), ai(true), jsonMapper);

        assertThat(mockService.analyze("Java ve Docker", AiTestData.javaJob(), AiOperation.CV_ANALYSIS).matchScore()).isEqualTo(40);
        assertThat(mockService.firstQuestion("cv", AiTestData.javaJob(), DifficultyLevel.MEDIUM).text()).isNotBlank();
        assertThat(mockService.evaluateAnswer("cv", AiTestData.javaJob(), 5, 5, DifficultyLevel.HARD, "Soru?", "Cevap", List.of())
                .sessionSummary()).isNotBlank();
        assertThat(mockService.modelName()).isEqualTo("mock");
        verify(callLogger, times(0)).record(any(), any(), any(), any(), anyLong(), eq(true), any());
    }

    @Test
    @DisplayName("CV kontrolü mock modda doğrulanmış rapor döner; dış çağrı ve log yok")
    void cvKontroluMockModundaDogrulanmisRaporDoner() {
        GeminiService mockService = new GeminiService(null, new PromptBuilder(app(Duration.ofSeconds(60))),
                new AiResponseValidator(), callLogger, new MockAiResponder(), gemini("", ""), ai(true), jsonMapper);

        CvCheckAiResult result = mockService.cvCheck(TestPdfs.SAMPLE_CV, AiTestData.javaJob());

        assertThat(result.requirements()).hasSizeGreaterThanOrEqualTo(3);
        assertThat(result.interviewQuestions()).hasSize(3);
        verify(callLogger, times(0)).record(any(), any(), any(), any(), anyLong(), eq(true), any());
    }

    @Test
    @DisplayName("CV kontrolünde geçersiz yanıt (2 soru) bir kez tekrarlanır; işlem QUICK_ANALYSIS olarak loglanır")
    void cvKontroluGecersizYanittaBirKezTekrarlar() {
        CvCheckAiResult valid = new MockAiResponder().cvCheck(TestPdfs.SAMPLE_CV, AiTestData.javaJob());
        CvCheckAiResult invalid = new CvCheckAiResult(valid.verdict(), valid.summary(), valid.matchScore(),
                valid.scoreBreakdown(), valid.requirements(), valid.keywords(), valid.contentIssues(),
                valid.improvements(), valid.interviewQuestions().subList(0, 2));
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.generationConfig.responseSchema.properties.interviewQuestions").exists())
                .andRespond(withSuccess(geminiResponse(invalid), MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andRespond(withSuccess(geminiResponse(valid), MediaType.APPLICATION_JSON));

        assertThat(service.cvCheck(TestPdfs.SAMPLE_CV, AiTestData.javaJob()).interviewQuestions()).hasSize(3);
        verify(callLogger).record(eq(AiOperation.QUICK_ANALYSIS), any(), any(), any(), anyLong(), eq(false), any());
        verify(callLogger).record(eq(AiOperation.QUICK_ANALYSIS), any(), any(), any(), anyLong(), eq(true), any());
        server.verify();
    }

    @Test
    @DisplayName("Kullanıcının beklediği çağrıda süre yetmiyorsa geçersiz yanıt tekrarlanmaz, hata hemen döner")
    void kullaniciIstegindeSureYetmezseTekrarlanmaz() {
        // Toplam sınır = bir denemenin en kötü süresi (5 + 60 sn): ilk deneme yapılır, ikincisine yer kalmaz
        GeminiService tight = serviceWithSyncDeadline(Duration.ofSeconds(65));
        server.expect(ExpectedCount.once(), requestTo(URL))
                .andRespond(withSuccess(wrapText("{bozuk"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> tight.cvCheck(TestPdfs.SAMPLE_CV, AiTestData.javaJob()))
                .isInstanceOf(AiResponseValidationException.class);
        server.verify();
    }

    @Test
    @DisplayName("Arka plan analizi süre sınırına tabi değildir; geçersiz yanıt yine bir kez tekrarlanır")
    void arkaPlanAnaliziSureSinirinaTabiDegil() {
        GeminiService tight = serviceWithSyncDeadline(Duration.ofSeconds(65));
        server.expect(ExpectedCount.times(2), requestTo(URL))
                .andRespond(withSuccess(wrapText("{bozuk"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> tight.analyze("cv", AiTestData.javaJob(), AiOperation.CV_ANALYSIS))
                .isInstanceOf(AiResponseValidationException.class);
        server.verify();
    }

    /** Aynı sahte sunucuya bağlı, kullanıcı isteği süre sınırı verilen servis. */
    private GeminiService serviceWithSyncDeadline(Duration syncDeadline) {
        GeminiProperties base = gemini("anahtar", "test-model");
        GeminiProperties props = new GeminiProperties(base.api(), base.model(), base.embedding(), base.temperature(),
                base.connectTimeout(), base.readTimeout(), base.maxConcurrency(), syncDeadline);
        RestClient.Builder builder = RestClientConfig.geminiRestClientBuilder(props);
        server = MockRestServiceServer.bindTo(builder).build();
        return new GeminiService(new GeminiClient(builder.build()), new PromptBuilder(app(Duration.ofSeconds(60))),
                new AiResponseValidator(), callLogger, new MockAiResponder(), props, ai(false), jsonMapper);
    }

    private String geminiResponse(Object result) {
        return wrapText(jsonMapper.writeValueAsString(result));
    }

    /** Model metnini Gemini yanıt zarfına koyar. */
    private String wrapText(String text) {
        return jsonMapper.writeValueAsString(java.util.Map.of(
                "candidates", List.of(java.util.Map.of(
                        "content", java.util.Map.of("role", "model", "parts", List.of(java.util.Map.of("text", text))),
                        "finishReason", "STOP")),
                "usageMetadata", java.util.Map.of("promptTokenCount", 120, "candidatesTokenCount", 80)));
    }
}
