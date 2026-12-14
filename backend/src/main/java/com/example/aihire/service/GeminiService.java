package com.example.aihire.service;

import com.example.aihire.config.AiProperties;
import com.example.aihire.config.GeminiProperties;
import com.example.aihire.config.TransientAiFailurePredicate;
import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.CvCheckAiResult;
import com.example.aihire.dto.response.InterviewEvaluationResult;
import com.example.aihire.dto.response.InterviewQuestionResult;
import com.example.aihire.enums.AiOperation;
import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.exception.AiResponseValidationException;
import com.example.aihire.exception.ExternalAiException;
import com.example.aihire.service.GeminiApiModels.Candidate;
import com.example.aihire.service.GeminiApiModels.GenerateContentResponse;
import com.example.aihire.service.GeminiApiModels.Part;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Yapay zekâ işlemlerinin tek giriş noktası: CV analizi, hızlı analiz, mülakat sorusu ve cevap değerlendirmesi.
 * <p>
 * Akış: {@link PromptBuilder} ile istem → {@link GeminiClient} ile çağrı (retry + eşzamanlılık sınırı) →
 * JSON ayrıştırma → {@link AiResponseValidator} ile doğrulama → {@code ai_call_logs} kaydı.
 * <ul>
 *   <li>Yanıt ayrıştırılamaz veya doğrulamadan geçemezse istek <b>bir kez</b> tekrarlanır; yine geçersizse
 *       {@link AiResponseValidationException} fırlar (başvuru FAILED olur).</li>
 *   <li>HTTP hataları kullanıcıya gösterilebilir Türkçe mesajlı {@link ExternalAiException}'a çevrilir;
 *       Gemini'nin yanıt gövdesi (içerik yankılayabilir) mesaja konmaz.</li>
 *   <li>{@code ai.mock.enabled=true} iken dış çağrı yapılmaz, {@link MockAiResponder} kullanılır.</li>
 * </ul>
 */
@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    /** Mock modda {@code applications.ai_model_version}'a yazılan değer. */
    public static final String MOCK_MODEL = "mock";

    /** Modelin içerik üretmeyi reddettiği bitiş nedenleri. */
    private static final Set<String> BLOCKED_FINISH_REASONS =
            Set.of("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII", "OTHER");

    private final GeminiClient client;
    private final PromptBuilder promptBuilder;
    private final AiResponseValidator validator;
    private final AiCallLogger callLogger;
    private final MockAiResponder mock;
    private final GeminiProperties properties;
    private final boolean mockEnabled;
    private final JsonMapper jsonMapper;

    public GeminiService(GeminiClient client, PromptBuilder promptBuilder, AiResponseValidator validator,
                         AiCallLogger callLogger, MockAiResponder mock, GeminiProperties properties,
                         AiProperties aiProperties, JsonMapper jsonMapper) {
        this.client = client;
        this.promptBuilder = promptBuilder;
        this.validator = validator;
        this.callLogger = callLogger;
        this.mock = mock;
        this.properties = properties;
        this.mockEnabled = aiProperties.mockEnabled();
        this.jsonMapper = jsonMapper;
    }

    /** Analizi üreten modelin adı ({@code applications.ai_model_version}). */
    public String modelName() {
        return mockEnabled ? MOCK_MODEL : properties.model();
    }

    // =====================================================================
    // İşlemler
    // =====================================================================

    /**
     * CV / ilan uyum analizi.
     *
     * @param maskedCv  {@link PiiMaskingService} ile maskelenmiş CV metni
     * @param operation {@code CV_ANALYSIS} (başvuru / toplu yükleme) veya {@code QUICK_ANALYSIS}
     */
    public AiAnalysisResult analyze(String maskedCv, JobContext job, AiOperation operation) {
        // Başvuru ve toplu yükleme analizi arka planda koşar: bekleyen istemci yok, süre sınırı gerekmez
        return execute(operation, AiDeadline.none(),
                () -> mock.analyze(maskedCv, job),
                promptBuilder.analysis(maskedCv, job),
                AiResponseSchemas.analysis(),
                AiAnalysisResult.class,
                validator::validateAnalysis);
    }

    /**
     * Adayın başvurmadan önce CV'sini ilana göre içerik açısından değerlendirmesi (ATS'nin ölçülebilen kısmı
     * burada değil, sunucuda hesaplanır). Çağrı {@code ai_call_logs}'ta {@code QUICK_ANALYSIS} olarak kaydedilir.
     */
    public CvCheckAiResult cvCheck(String maskedCv, JobContext job) {
        return execute(AiOperation.QUICK_ANALYSIS, AiDeadline.forUserRequest(properties),
                () -> mock.cvCheck(maskedCv, job),
                promptBuilder.cvCheck(maskedCv, job),
                AiResponseSchemas.cvCheck(),
                CvCheckAiResult.class,
                validator::validateCvCheck);
    }

    /** Mülakatın ilk sorusu. */
    public InterviewQuestionResult firstQuestion(String maskedCv, JobContext job, DifficultyLevel difficulty) {
        return execute(AiOperation.INTERVIEW_QUESTION, AiDeadline.forUserRequest(properties),
                () -> mock.firstQuestion(maskedCv, job, difficulty),
                promptBuilder.firstQuestion(maskedCv, job, difficulty),
                AiResponseSchemas.question(),
                InterviewQuestionResult.class,
                validator::validateQuestion);
    }

    /** Cevabın puanlanması ve (son tur değilse) sonraki soru; son turda oturum özeti. */
    public InterviewEvaluationResult evaluateAnswer(String maskedCv, JobContext job, int turnNumber, int totalTurns,
                                                    DifficultyLevel difficulty, String question, String answer,
                                                    List<PreviousTurn> previousTurns) {
        boolean lastTurn = turnNumber >= totalTurns;
        return execute(AiOperation.INTERVIEW_EVALUATION, AiDeadline.forUserRequest(properties),
                () -> mock.evaluate(maskedCv, job, turnNumber, totalTurns, difficulty, question, answer),
                promptBuilder.evaluation(maskedCv, job, turnNumber, totalTurns, difficulty, question, answer, previousTurns),
                AiResponseSchemas.evaluation(),
                InterviewEvaluationResult.class,
                result -> validator.validateEvaluation(result, lastTurn));
    }

    // =====================================================================
    // Ortak çalıştırma
    // =====================================================================

    /**
     * @param deadline kullanıcının beklediği işlemlerde toplam süre sınırı; arka plan işlerinde {@link AiDeadline#none()}
     */
    private <T> T execute(AiOperation operation, AiDeadline deadline, Supplier<T> mockResult, Prompt prompt, Map<String, Object> schema,
                          Class<T> type, Consumer<T> validation) {
        if (mockEnabled) {
            T result = mockResult.get();
            validation.accept(result);
            return result;
        }
        Map<String, Object> body = requestBody(prompt, schema);
        // Ayrıştırma veya doğrulama hatasında istek bir kez daha gönderilir (Bölüm 6.2)
        for (int attempt = 1; ; attempt++) {
            try {
                return callOnce(operation, body, type, validation, deadline);
            } catch (AiResponseValidationException e) {
                // Tekrara süre kalmadıysa asıl hata (geçersiz yanıt) bildirilir; boş bir çağrı da loglanmaz
                if (attempt >= 2 || !deadline.hasTimeForAttempt()) {
                    throw e;
                }
                log.warn("Geçersiz AI yanıtı ({}), istek bir kez tekrarlanıyor: {}", operation, e.getMessage());
            }
        }
    }

    /**
     * Tek çağrı. Ayrıştırma ve doğrulama da burada yapılır ki {@code ai_call_logs.success} yalnızca
     * kullanılabilir bir yanıt geldiğinde {@code true} olsun; böylece modelin geçersiz yanıt oranı izlenebilir.
     */
    private <T> T callOnce(AiOperation operation, Map<String, Object> body, Class<T> type, Consumer<T> validation,
                           AiDeadline deadline) {
        CallStats stats = new CallStats(deadline);
        long start = System.nanoTime();
        boolean success = false;
        Integer promptTokens = null;
        Integer outputTokens = null;
        try {
            GenerateContentResponse response = client.generateContent(properties.model(), body, stats);
            if (response != null && response.usageMetadata() != null) {
                promptTokens = response.usageMetadata().promptTokenCount();
                outputTokens = response.usageMetadata().candidatesTokenCount();
            }
            T result = parse(extractText(response), type);
            validation.accept(result);
            success = true;
            return result;
        } catch (RestClientException e) {
            throw toExternal(e);
        } finally {
            callLogger.record(operation, properties.model(), promptTokens, outputTokens,
                    (System.nanoTime() - start) / 1_000_000, success, stats);
        }
    }

    /** Gemini {@code generateContent} istek gövdesi. */
    private Map<String, Object> requestBody(Prompt prompt, Map<String, Object> schema) {
        return Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", prompt.systemInstruction()))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt.userContent())))),
                "generationConfig", Map.of(
                        "temperature", properties.temperature(),
                        "responseMimeType", "application/json",
                        "responseSchema", schema));
    }

    /** Yanıttaki metin parçalarını birleştirir; içerik engellendiyse kalıcı hata fırlatır. */
    private static String extractText(GenerateContentResponse response) {
        if (response == null) {
            throw new AiResponseValidationException("Yapay zekâ yanıtı boş.");
        }
        if (response.promptFeedback() != null && response.promptFeedback().blockReason() != null) {
            throw new ExternalAiException("Yapay zekâ servisi bu içerik için yanıt üretmedi.", false, null);
        }
        if (response.candidates() == null || response.candidates().isEmpty()) {
            throw new AiResponseValidationException("Yapay zekâ yanıtında sonuç yok.");
        }
        Candidate candidate = response.candidates().getFirst();
        if (candidate.finishReason() != null && BLOCKED_FINISH_REASONS.contains(candidate.finishReason())) {
            throw new ExternalAiException("Yapay zekâ servisi bu içerik için yanıt üretmedi.", false, null);
        }
        if (candidate.content() == null || candidate.content().parts() == null) {
            throw new AiResponseValidationException("Yapay zekâ yanıtında metin yok.");
        }
        String text = candidate.content().parts().stream()
                .filter(part -> !Boolean.TRUE.equals(part.thought()))
                .map(Part::text)
                .filter(Objects::nonNull)
                .collect(Collectors.joining());
        if (text.isBlank()) {
            throw new AiResponseValidationException("Yapay zekâ yanıtında metin yok.");
        }
        return text;
    }

    private <T> T parse(String json, Class<T> type) {
        try {
            return jsonMapper.readValue(stripCodeFence(json), type);
        } catch (JacksonException e) {
            // Ayrıntı (yanıt içeriği) mesaja konmaz
            throw new AiResponseValidationException("Yapay zekâ yanıtı beklenen JSON biçiminde değil.");
        }
    }

    /** Bazı modeller JSON'u ```json ... ``` bloğu içinde döndürebilir. */
    static String stripCodeFence(String text) {
        String trimmed = text.strip();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                return trimmed.substring(firstNewline + 1, lastFence).strip();
            }
        }
        return trimmed;
    }

    /** Yeniden denemeler tükendikten sonra kalan HTTP hatasını kullanıcıya gösterilebilir hataya çevirir. */
    static ExternalAiException toExternal(RestClientException e) {
        if (e instanceof ResourceAccessException) {
            return new ExternalAiException("Yapay zekâ servisi zamanında yanıt vermedi. Lütfen daha sonra yeniden deneyin.", true, e);
        }
        boolean temporary = TransientAiFailurePredicate.isTransient(e);
        if (temporary) {
            return new ExternalAiException("Yapay zekâ servisi şu anda yoğun. Lütfen daha sonra yeniden deneyin.", true, e);
        }
        int status = e instanceof RestClientResponseException r ? r.getStatusCode().value() : 0;
        return new ExternalAiException("Yapay zekâ servisi isteği işleyemedi"
                + (status > 0 ? " (HTTP " + status + ")." : "."), false, e);
    }
}
