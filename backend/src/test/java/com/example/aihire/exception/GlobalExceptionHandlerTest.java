package com.example.aihire.exception;

import com.example.aihire.dto.request.CreateJobRequest;
import com.example.aihire.dto.request.UpdateApplicationStatusRequest;
import com.example.aihire.entity.Application;
import com.example.aihire.enums.ApplicationStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.context.annotation.Profile;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GlobalExceptionHandler'ın her hata türünü doğru HTTP durumu ve standart JSON ile döndürdüğünü doğrular.
 * <p>
 * Spring bağlamı başlatılmaz: "standalone" MockMvc yalnızca test controller'ı ve handler'ı yükler (hızlıdır).
 * Test controller'ı aşağıda tanımlıdır ve her uç belirli bir hatayı tetikler.
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    // =====================================================================
    // Uygulamaya özgü hatalar
    // =====================================================================

    @Test
    @DisplayName("Desteklenmeyen Accept başlığı 500 değil 406 döner (gövde yine JSON)")
    void notAcceptable() throws Exception {
        mockMvc.perform(get("/test/json").accept(org.springframework.http.MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.code").value("NOT_ACCEPTABLE"));
    }

    @Test
    @DisplayName("Eksik zorunlu header 400 döner")
    void missingHeader() throws Exception {
        mockMvc.perform(get("/test/header"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    @DisplayName("İstemci bağlantıyı kapattıysa (SSE) yanıt gövdesi yazılmaz ve 500 üretilmez")
    void clientGoneIsIgnored() throws Exception {
        mockMvc.perform(get("/test/client-gone"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(""));
    }

    @Test
    @DisplayName("ResourceNotFoundException -> 404 ve standart gövde")
    void notFound() throws Exception {
        mockMvc.perform(get("/test/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Başvuru bulunamadı: 42"))
                .andExpect(jsonPath("$.path").value("/test/not-found"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors", hasSize(0)));
    }

    @Test
    @DisplayName("InvalidStateTransitionException -> 409")
    void invalidState() throws Exception {
        mockMvc.perform(get("/test/state"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"))
                .andExpect(jsonPath("$.message", containsString("PROCESSING")));
    }

    @Test
    @DisplayName("BusinessRuleException -> 422")
    void businessRule() throws Exception {
        mockMvc.perform(get("/test/business"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    @DisplayName("RateLimitExceededException -> 429 ve Retry-After header'ı")
    void rateLimit() throws Exception {
        mockMvc.perform(get("/test/rate"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.code").value("RATE_LIMIT_EXCEEDED"));
    }

    @Test
    @DisplayName("Geçici AI hatası -> 503, kalıcı AI hatası -> 502")
    void aiErrors() throws Exception {
        mockMvc.perform(get("/test/ai-temporary"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_SERVICE_UNAVAILABLE"));
        mockMvc.perform(get("/test/ai-permanent"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("AI_SERVICE_ERROR"));
    }

    // =====================================================================
    // Validation
    // =====================================================================

    @Test
    @DisplayName("Geçersiz DTO -> 400, hatalı alanlar fieldErrors içinde listelenir")
    void bodyValidation() throws Exception {
        String body = """
                {"title":"","companyName":"Örnek","description":"Açıklama","requiredSkills":[],"minExperienceYears":50}
                """;
        mockMvc.perform(post("/test/jobs").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors", hasSize(3)))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'title')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'requiredSkills')]").exists())
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'minExperienceYears')]").exists());
    }

    @Test
    @DisplayName("Geçerli DTO controller'a ulaşır (200)")
    void validBodyPasses() throws Exception {
        String body = """
                {"title":"Backend","companyName":"Örnek","description":"Açıklama","requiredSkills":["Java"],"minExperienceYears":2}
                """;
        mockMvc.perform(post("/test/jobs").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(content().string("Backend"));
    }

    @Test
    @DisplayName("Nesne seviyesindeki kural (@AssertTrue) ihlali fieldErrors içinde döner")
    void objectLevelValidation() throws Exception {
        mockMvc.perform(post("/test/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ANALYZED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("decisionStatus"));
    }

    @Test
    @DisplayName("@RequestParam kısıtı ihlali (@Min) -> 400 VALIDATION_FAILED")
    void parameterValidation() throws Exception {
        mockMvc.perform(get("/test/min").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("page"));
    }

    // =====================================================================
    // Okunamayan istekler
    // =====================================================================

    @Test
    @DisplayName("Bozuk JSON -> 400 MALFORMED_REQUEST")
    void malformedJson() throws Exception {
        mockMvc.perform(post("/test/jobs").contentType(MediaType.APPLICATION_JSON).content("{bozuk json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    @DisplayName("Enum'a uymayan değer -> 400 MALFORMED_REQUEST")
    void unknownEnumValue() throws Exception {
        mockMvc.perform(post("/test/status").contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"HIRED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    @DisplayName("Yanlış tipte path değişkeni ve eksik parametre -> 400")
    void typeMismatchAndMissingParam() throws Exception {
        mockMvc.perform(get("/test/items/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Geçersiz parametre değeri: id"));
        mockMvc.perform(get("/test/param"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Zorunlu parametre eksik: jobId"));
    }

    @Test
    @DisplayName("Desteklenmeyen HTTP metodu -> 405")
    void methodNotAllowed() throws Exception {
        mockMvc.perform(post("/test/not-found"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    // =====================================================================
    // Veritabanı ve beklenmeyen hatalar
    // =====================================================================

    @Test
    @DisplayName("Optimistic lock çakışması -> 409 CONCURRENT_MODIFICATION")
    void optimisticLock() throws Exception {
        mockMvc.perform(get("/test/lock"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    @DisplayName("Veritabanı kısıt ihlali -> 409, SQL ayrıntısı istemciye sızmaz")
    void dataIntegrityHidesSql() throws Exception {
        mockMvc.perform(get("/test/integrity"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DATA_CONFLICT"))
                .andExpect(content().string(not(containsString("uk_candidate_job"))));
    }

    @Test
    @DisplayName("Beklenmeyen hata -> 500, iç ayrıntı istemciye sızmaz")
    void unexpectedErrorHidesDetails() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("Beklenmeyen bir hata oluştu."))
                .andExpect(content().string(not(containsString("gizli"))));
    }

    @Test
    @DisplayName("Controller içindeki @PreAuthorize reddi -> 403 (500 değil)")
    void accessDenied() throws Exception {
        mockMvc.perform(get("/test/denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    @DisplayName("Yanlış e-posta/şifre -> 401 INVALID_CREDENTIALS; diğer kimlik hataları -> 401 UNAUTHORIZED")
    void badCredentials() throws Exception {
        mockMvc.perform(get("/test/bad-credentials"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("E-posta veya şifre hatalı."));
        mockMvc.perform(get("/test/unauthenticated"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("Asenkron kuyruk dolu -> 503 SERVICE_BUSY")
    void taskRejected() throws Exception {
        mockMvc.perform(get("/test/busy"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_BUSY"));
    }

    // =====================================================================
    // Hataları tetikleyen test controller'ı
    // =====================================================================

    /**
     * Yalnızca bu sınıfın "standalone" MockMvc'si için. Profile bağlıdır; aksi halde bileşen taramasıyla
     * her @SpringBootTest bağlamına yüklenir ve oralarda gereksiz /test/* uçları oluşurdu.
     * (Standalone kurulum profili dikkate almaz; nesne doğrudan verildiği için burada çalışır.)
     */
    @RestController
    @Profile("exception-handler-test")
    @RequestMapping("/test")
    static class TestController {

        @GetMapping("/json")
        java.util.Map<String, String> json() {
            return java.util.Map.of("ad", "değer");
        }

        @GetMapping("/header")
        String header(@org.springframework.web.bind.annotation.RequestHeader("X-Zorunlu") String value) {
            return value;
        }

        @GetMapping("/client-gone")
        void clientGone() throws java.io.IOException {
            throw new org.springframework.web.context.request.async.AsyncRequestNotUsableException("istemci kapandı");
        }

        @GetMapping("/not-found")
        void notFound() {
            throw ResourceNotFoundException.of("Başvuru", 42);
        }

        @GetMapping("/state")
        void state() {
            throw InvalidStateTransitionException.of(ApplicationStatus.PROCESSING, ApplicationStatus.SHORTLISTED);
        }

        @GetMapping("/business")
        void business() {
            throw new BusinessRuleException("Profil CV'si yüklenmeden öneri alınamaz.");
        }

        @GetMapping("/rate")
        void rate() {
            throw new RateLimitExceededException(30);
        }

        @GetMapping("/ai-temporary")
        void aiTemporary() {
            throw new ExternalAiException("Zaman aşımı", true, null);
        }

        @GetMapping("/ai-permanent")
        void aiPermanent() {
            throw new ExternalAiException("Geçersiz API anahtarı", false, null);
        }

        @PostMapping("/jobs")
        String createJob(@Valid @RequestBody CreateJobRequest request) {
            return request.title();
        }

        @PostMapping("/status")
        String updateStatus(@Valid @RequestBody UpdateApplicationStatusRequest request) {
            return request.status().name();
        }

        @GetMapping("/min")
        int min(@RequestParam @Min(0) int page) {
            return page;
        }

        @GetMapping("/items/{id}")
        Long item(@PathVariable Long id) {
            return id;
        }

        @GetMapping("/param")
        Long param(@RequestParam Long jobId) {
            return jobId;
        }

        @GetMapping("/lock")
        void lock() {
            throw new ObjectOptimisticLockingFailureException(Application.class, 1L);
        }

        @GetMapping("/integrity")
        void integrity() {
            throw new DataIntegrityViolationException("duplicate key value violates unique constraint \"uk_candidate_job\"");
        }

        @GetMapping("/denied")
        void denied() {
            throw new org.springframework.security.authorization.AuthorizationDeniedException("reddedildi");
        }

        @GetMapping("/bad-credentials")
        void badCredentials() {
            throw new org.springframework.security.authentication.BadCredentialsException("yanlış şifre");
        }

        @GetMapping("/unauthenticated")
        void unauthenticated() {
            throw new org.springframework.security.authentication.InsufficientAuthenticationException("oturum yok");
        }

        @GetMapping("/busy")
        void busy() {
            throw new org.springframework.core.task.TaskRejectedException("kuyruk dolu");
        }

        @GetMapping("/boom")
        void boom() {
            throw new IllegalStateException("gizli iç ayrıntı");
        }
    }
}
