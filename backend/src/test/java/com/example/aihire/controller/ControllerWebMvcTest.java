package com.example.aihire.controller;

import com.example.aihire.config.ClockConfig;
import com.example.aihire.config.PropertiesConfig;
import com.example.aihire.config.RateLimitConfig;
import com.example.aihire.config.SecurityConfig;
import com.example.aihire.dto.request.ApplicationSearchCriteria;
import com.example.aihire.dto.response.JobPostingResponse;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.security.CustomUserDetailsService;
import com.example.aihire.security.JwtService;
import com.example.aihire.security.SseTicketService;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.ApplicationService;
import com.example.aihire.service.AuthService;
import com.example.aihire.service.BatchUploadService;
import com.example.aihire.service.ConsentService;
import com.example.aihire.service.InterviewService;
import com.example.aihire.service.JobPostingService;
import com.example.aihire.service.SseNotificationService;
import com.example.aihire.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static com.example.aihire.support.SecurityTestData.TEST_JWT_SECRET;
import static com.example.aihire.support.SecurityTestData.authView;
import static com.example.aihire.support.SecurityTestData.candidate;
import static com.example.aihire.support.SecurityTestData.recruiter;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Controller katmanı (@WebMvcTest + gerçek güvenlik zinciri; servisler mock'lanır):
 * adresler, HTTP durum kodları, rol kontrolleri, istek doğrulama, multipart bağlama, sayfa boyutu sınırı,
 * PDF indirme başlıkları ve SSE bileti. İş kuralları servis entegrasyon testlerinde doğrulanır.
 */
@WebMvcTest(controllers = {AuthController.class, UserController.class, JobPostingController.class,
        ApplicationController.class, BatchUploadController.class, InterviewController.class, SseController.class})
@Import({SecurityConfig.class, PropertiesConfig.class, RateLimitConfig.class, ClockConfig.class,
        JwtService.class, CustomUserDetailsService.class, SseTicketService.class})
@TestPropertySource(properties = {
        "jwt.secret=" + TEST_JWT_SECRET,
        "app.rate-limit.enabled=false"
})
class ControllerWebMvcTest {

    private static final UserPrincipal CANDIDATE = candidate(1L);
    private static final UserPrincipal RECRUITER = recruiter(2L);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private SseTicketService ticketService;

    @MockitoBean
    private UserRepository userRepository;
    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private UserService userService;
    @MockitoBean
    private ConsentService consentService;
    @MockitoBean
    private JobPostingService jobPostingService;
    @MockitoBean
    private ApplicationService applicationService;
    @MockitoBean
    private BatchUploadService batchUploadService;
    @MockitoBean
    private InterviewService interviewService;
    @MockitoBean
    private SseNotificationService sseNotificationService;

    @BeforeEach
    void setUp() {
        when(userRepository.findAuthById(1L)).thenReturn(Optional.of(authView(1L, "aday@test.com", UserRole.CANDIDATE)));
        when(userRepository.findAuthById(2L)).thenReturn(Optional.of(authView(2L, "ik@test.com", UserRole.RECRUITER)));
    }

    // ------------------------------------------------------------------ ilanlar

    @Test
    @DisplayName("İlan detayı herkese açık: token yoksa servise null kullanıcı gider; token varsa kullanıcı gider")
    void jobDetailOptionalPrincipal() throws Exception {
        mockMvc.perform(get("/api/jobs/7")).andExpect(status().isOk());
        verify(jobPostingService).getJob(eq(7L), isNull());

        mockMvc.perform(get("/api/jobs/7").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER))).andExpect(status().isOk());
        verify(jobPostingService).getJob(eq(7L), argThat(p -> p != null && p.id() == 2L));
    }

    @Test
    @DisplayName("Liste: filtreler servise geçer, sayfa boyutu en fazla 100'e indirilir, varsayılan 20")
    void jobSearchPaging() throws Exception {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

        mockMvc.perform(get("/api/jobs").param("skill", "Java").param("size", "500").param("page", "2"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/jobs")).andExpect(status().isOk());

        verify(jobPostingService, org.mockito.Mockito.times(2)).search(any(), pageable.capture());
        assertThat(pageable.getAllValues().get(0).getPageSize()).isEqualTo(100);
        assertThat(pageable.getAllValues().get(0).getPageNumber()).isEqualTo(2);
        assertThat(pageable.getAllValues().get(1).getPageSize()).isEqualTo(20);
        verify(jobPostingService).search(argThat(c -> c != null && "Java".equals(c.skill())), any());
    }

    @Test
    @DisplayName("İlan oluşturma: İK → 201 + Location; aday → 403; eksik alanlar → 400 ve alan hataları")
    void createJob() throws Exception {
        when(jobPostingService.create(any(), any())).thenReturn(new JobPostingResponse(15L, "Java", "Firma", "Açıklama",
                List.of("Java"), 2, true, 2L, Instant.now(), Instant.now(), null));
        String body = """
                {"title":"Java","companyName":"Firma","description":"Açıklama","requiredSkills":["Java"],"minExperienceYears":2}
                """;

        mockMvc.perform(post("/api/jobs").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, endsWith("/api/jobs/15")))
                .andExpect(jsonPath("$.id").value(15));
        mockMvc.perform(post("/api/jobs").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mockMvc.perform(post("/api/jobs").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[?(@.field == 'companyName')]").exists());
    }

    @Test
    @DisplayName("Havuz araması: limit 1-50 dışında 400; rol yetersizse 403")
    void matchingCandidatesLimit() throws Exception {
        mockMvc.perform(get("/api/jobs/3/matching-candidates").param("limit", "51")
                        .header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/jobs/3/matching-candidates").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/jobs/3/matching-candidates").param("limit", "10")
                        .header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isOk());
        verify(jobPostingService).matchingCandidates(eq(3L), any(), eq(10));
    }

    // ------------------------------------------------------------------ başvurular

    @Test
    @DisplayName("Başvuru: multipart jobId + file → 202; İK başvuramaz (403); token yoksa 401")
    void apply() throws Exception {
        MockMultipartFile file = pdf("file", "cv.pdf");

        mockMvc.perform(multipart("/api/applications/apply").file(file).param("jobId", "9")
                        .header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE)))
                .andExpect(status().isAccepted());
        verify(applicationService).apply(argThat(p -> p.id() == 1L), eq(9L), argThat(f -> "cv.pdf".equals(f.getOriginalFilename())));

        mockMvc.perform(multipart("/api/applications/apply").file(file).param("jobId", "9")
                        .header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/applications/apply").file(file).param("jobId", "9"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Toplu yükleme: birden çok dosya ve rıza beyanı servise geçer → 202; dosya yoksa boş liste gider")
    void batchUpload() throws Exception {
        mockMvc.perform(multipart("/api/applications/batch-upload")
                        .file(pdf("files", "a.pdf")).file(pdf("files", "b.pdf"))
                        .param("jobId", "4").param("consentDeclared", "true")
                        .header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isAccepted());
        verify(batchUploadService).upload(any(), eq(4L), argThat((List<MultipartFile> files) -> files.size() == 2), eq(true));

        mockMvc.perform(multipart("/api/applications/batch-upload").param("jobId", "4")
                        .header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isAccepted());
        verify(batchUploadService).upload(any(), eq(4L), argThat(List::isEmpty), eq(false));
    }

    @Test
    @DisplayName("CV kontrolü yalnızca aday kullanabilir (İK 403)")
    void cvKontroluYalnizcaAday() throws Exception {
        mockMvc.perform(multipart("/api/applications/cv-check").file(pdf("file", "cv.pdf"))
                        .param("jobId", "5").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(multipart("/api/applications/cv-check").file(pdf("file", "cv.pdf"))
                        .param("jobId", "5").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE)))
                .andExpect(status().isOk());
        verify(applicationService).cvCheck(any(), eq(5L), isNull(), any());
    }

    @Test
    @DisplayName("CV kontrolünde ilan metni 10.000 karakteri aşarsa 400")
    void cvKontroluIlanMetni10000KarakteriAsarsa400() throws Exception {
        mockMvc.perform(multipart("/api/applications/cv-check").file(pdf("file", "cv.pdf"))
                        .param("jobText", "x".repeat(10_001)).header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("İK başvuru listesi filtreleri bağlanır; minScore 100'ü aşarsa 400")
    void recruiterSearch() throws Exception {
        mockMvc.perform(get("/api/applications").param("jobId", "4").param("status", "ANALYZED")
                        .param("minScore", "70").param("source", "RECRUITER_UPLOAD")
                        .header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isOk());
        verify(applicationService).search(any(), eq(new ApplicationSearchCriteria(4L, ApplicationStatus.ANALYZED, 70,
                ApplicationSource.RECRUITER_UPLOAD)), any());

        mockMvc.perform(get("/api/applications").param("minScore", "101").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/applications").param("status", "YOK").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("İK kararı yalnızca SHORTLISTED/REJECTED kabul eder; diğer durum 400 ve servis çağrılmaz")
    void decisionStatusValidation() throws Exception {
        mockMvc.perform(patch("/api/applications/5/status").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PROCESSING\"}"))
                .andExpect(status().isBadRequest());
        verify(applicationService, never()).updateStatus(any(), any(), any());

        mockMvc.perform(patch("/api/applications/5/status").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk());
        verify(applicationService).updateStatus(eq(5L), any(), eq(ApplicationStatus.SHORTLISTED));
    }

    @Test
    @DisplayName("CV indirme: application/pdf, Türkçe dosya adı UTF-8 ile, nosniff")
    void downloadCv() throws Exception {
        when(applicationService.downloadCv(eq(5L), any()))
                .thenReturn(new ApplicationService.CvFile("ayşe_cv.pdf", "%PDF-1.4".getBytes()));

        mockMvc.perform(get("/api/applications/5/cv").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("filename*=UTF-8''ay%C5%9Fe_cv.pdf")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes("%PDF-1.4".getBytes()));
    }

    @Test
    @DisplayName("Yeniden analiz ve başvuru 202; geri çekme yalnızca aday")
    void acceptedEndpoints() throws Exception {
        mockMvc.perform(post("/api/applications/5/reanalyze").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isAccepted());
        mockMvc.perform(patch("/api/applications/5/withdraw").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/applications/5/withdraw").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE)))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------ profil, mülakat

    @Test
    @DisplayName("Profil: hesap silme 204; rıza güncelleme gövdesiz 400; veri dışa aktarma her role açık")
    void profileEndpoints() throws Exception {
        mockMvc.perform(delete("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE)))
                .andExpect(status().isNoContent());
        verify(consentService).deleteAccount(argThat(p -> p.id() == 1L));

        mockMvc.perform(patch("/api/users/me/consents").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/users/me/consents").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"talentPoolConsent\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/me/data-export").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Mülakat: başlatma 201; boş cevap ve aralık dışı tur 400; İK cevap gönderemez")
    void interviewEndpoints() throws Exception {
        mockMvc.perform(post("/api/interviews/start/5").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/interviews/8/answer").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"turnNumber\":6,\"answer\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.length()").value(2));
        mockMvc.perform(post("/api/interviews/8/answer").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"turnNumber\":1,\"answer\":\"cevap\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/interviews").param("applicationId", "5").header(HttpHeaders.AUTHORIZATION, bearer(RECRUITER)))
                .andExpect(status().isOk());
        verify(interviewService).listForApplication(eq(5L), argThat(p -> p.id() == 2L));
    }

    // ------------------------------------------------------------------ SSE

    @Test
    @DisplayName("SSE: bilet JWT ister; geçersiz veya tekrar kullanılan bilet 401 JSON; geçerli bilet akışı açar")
    void sseTicketFlow() throws Exception {
        mockMvc.perform(post("/api/sse/ticket")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/sse/subscribe").param("ticket", "uydurma").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(get("/api/sse/subscribe")).andExpect(status().isUnauthorized());
        verifyNoInteractions(sseNotificationService);

        when(sseNotificationService.subscribe(1L)).thenReturn(new SseEmitter());
        String ticket = ticketService.issue(1L).ticket();
        mockMvc.perform(get("/api/sse/subscribe").param("ticket", ticket).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted());
        verify(sseNotificationService).subscribe(1L);
        // Bilet tek kullanımlıktır
        mockMvc.perform(get("/api/sse/subscribe").param("ticket", ticket).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/sse/ticket").header(HttpHeaders.AUTHORIZATION, bearer(CANDIDATE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket").isNotEmpty());
    }

    private String bearer(UserPrincipal user) {
        return "Bearer " + jwtService.issue(user).token();
    }

    private static MockMultipartFile pdf(String part, String name) {
        return new MockMultipartFile(part, name, MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4".getBytes());
    }
}
