package com.example.aihire.service;

import com.example.aihire.config.CacheConfig;
import com.example.aihire.dto.request.SubmitAnswerRequest;
import com.example.aihire.dto.request.UpdateConsentsRequest;
import com.example.aihire.dto.response.UserDataExportResponse;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.AccessDeniedBusinessException;
import com.example.aihire.security.CustomUserDetailsService;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import com.example.aihire.support.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * KVKK veri hakları: havuz rızası, veri dışa aktarma ve hesap silme (kayıtlar, PDF dosyaları, JWT geçersizliği).
 */
class ConsentServiceIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private ConsentService service;
    @Autowired
    private ApplicationService applicationService;
    @Autowired
    private InterviewService interviewService;
    @Autowired
    private UserService userService;
    @Autowired
    private BatchUploadService batchUploadService;
    @Autowired
    private CustomUserDetailsService userDetailsService;
    @Autowired
    private JobPostingService jobPostingService;
    @Autowired
    private CacheManager cacheManager;

    private User recruiter;
    private User candidate;
    private JobPosting job;

    @BeforeEach
    void setUp() {
        recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        candidate = saveUser("aday@example.com", UserRole.CANDIDATE, false);
        job = saveJob(recruiter, "Java Developer", List.of("Java", "Spring Boot"));
    }

    @Test
    @DisplayName("Aday havuz rızasını verip geri çekebilir (zamanı tutulur); İK için işlem yasak")
    void updateConsents() {
        assertThat(service.updateConsents(principal(candidate), new UpdateConsentsRequest(true)).talentPoolConsent()).isTrue();
        User stored = userRepository.findById(candidate.getId()).orElseThrow();
        assertThat(stored.isTalentPoolConsent()).isTrue();
        assertThat(stored.getTalentPoolConsentAt()).isNotNull();

        assertThat(service.updateConsents(principal(candidate), new UpdateConsentsRequest(false)).talentPoolConsent()).isFalse();
        stored = userRepository.findById(candidate.getId()).orElseThrow();
        assertThat(stored.isTalentPoolConsent()).isFalse();
        assertThat(stored.getTalentPoolConsentAt()).isNull();

        assertThatThrownBy(() -> service.updateConsents(principal(recruiter), new UpdateConsentsRequest(true)))
                .isInstanceOf(AccessDeniedBusinessException.class);
    }

    @Test
    @DisplayName("Havuz rızası geri çekilince aday İK'nın havuz aramasından hemen çıkar, yeniden verilince döner")
    void consentControlsTalentPool() {
        service.updateConsents(principal(candidate), new UpdateConsentsRequest(true));
        Long applicationId = applyAndAnalyze(); // başvurunun CV vektörü havuz aramasında kullanılır
        JobPosting otherJob = saveJob(recruiter, "Backend Developer", List.of("Java", "PostgreSQL"));

        assertThat(jobPostingService.matchingCandidates(otherJob.getId(), principal(recruiter), null))
                .singleElement().satisfies(match -> {
                    assertThat(match.candidateId()).isEqualTo(candidate.getId());
                    assertThat(match.applicationId()).isEqualTo(applicationId);
                });

        service.updateConsents(principal(candidate), new UpdateConsentsRequest(false));
        assertThat(jobPostingService.matchingCandidates(otherJob.getId(), principal(recruiter), null)).isEmpty();

        service.updateConsents(principal(candidate), new UpdateConsentsRequest(true));
        assertThat(jobPostingService.matchingCandidates(otherJob.getId(), principal(recruiter), null)).hasSize(1);
    }

    @Test
    @DisplayName("Veri dışa aktarma: aday için profil, başvurular (analizle) ve mülakat oturumları; İK için yalnızca profil")
    void exportData() {
        Long applicationId = applyAndAnalyze();
        interviewService.start(applicationId, principal(candidate));

        UserDataExportResponse export = service.exportData(principal(candidate));
        assertThat(export.user().email()).isEqualTo("aday@example.com");
        assertThat(export.applications()).singleElement().satisfies(app -> {
            assertThat(app.id()).isEqualTo(applicationId);
            assertThat(app.aiMatchScore()).isNotNull();
        });
        assertThat(export.interviewSessions()).singleElement()
                .satisfies(session -> assertThat(session.turns()).hasSize(1));
        assertThat(export.exportedAt()).isNotNull();

        UserDataExportResponse recruiterExport = service.exportData(principal(recruiter));
        assertThat(recruiterExport.user().email()).isEqualTo("ik@example.com");
        assertThat(recruiterExport.applications()).isEmpty();
        assertThat(recruiterExport.interviewSessions()).isEmpty();
    }

    @Test
    @DisplayName("Aday hesabı silinince başvurular, oturumlar, profil CV'si ve PDF'ler silinir; token artık geçersiz")
    void deleteCandidate() {
        long filesBefore = storedFileCount();
        Long applicationId = applyAndAnalyze();
        Long sessionId = interviewService.start(applicationId, principal(candidate)).id();
        interviewService.submitAnswer(sessionId, principal(candidate),
                new SubmitAnswerRequest(1, "Önbellek ve indeks kullanırdım.", 10));
        userService.uploadProfileCv(principal(candidate), cvFile("profil.pdf", "profil"));
        assertThat(storedFileCount()).isEqualTo(filesBefore + 2);
        sseNotificationService.subscribe(candidate.getId());
        // İstatistik cache'i dolu: silmeden sonra başvurunun düşmüş olduğu görünmeli (eski değer kalmamalı)
        assertThat(jobPostingService.stats(job.getId(), principal(recruiter)).totalApplications()).isEqualTo(1);
        cache(CacheConfig.RECOMMENDED_JOBS).put(candidate.getId(), List.of());

        service.deleteAccount(principal(candidate));

        assertThat(userRepository.existsById(candidate.getId())).isFalse();
        assertThat(count("applications")).isZero();
        assertThat(count("interview_sessions")).isZero();
        assertThat(count("interview_turns")).isZero();
        assertThat(storedFileCount()).isEqualTo(filesBefore);
        assertThat(userDetailsService.loadUserById(candidate.getId())).isEmpty(); // JWT filtresi isteği reddeder
        assertThat(jobPostingService.stats(job.getId(), principal(recruiter)).totalApplications()).isZero();
        assertThat(cache(CacheConfig.RECOMMENDED_JOBS).get(candidate.getId())).isNull();
        // Açık SSE bağlantıları kapatılır
        assertThat(sseNotificationService.connectionCount(candidate.getId())).isZero();
        // İK ve ilan etkilenmez
        assertThat(userRepository.existsById(recruiter.getId())).isTrue();
        assertThat(jobPostingRepository.existsById(job.getId())).isTrue();
    }

    @Test
    @DisplayName("İK hesabı silinince ilanları, bu ilanlara yapılan başvurular, toplu yüklemeler ve PDF'ler silinir")
    void deleteRecruiter() {
        long filesBefore = storedFileCount();
        applyAndAnalyze();
        List<MultipartFile> files = List.of(new MockMultipartFile("files", "ayse.pdf", "application/pdf",
                TestPdfs.pdf(1, TestPdfs.SAMPLE_CV + "\nToplu")));
        batchUploadService.upload(principal(recruiter), job.getId(), files, true);
        awaitAnalysisIdle();
        assertThat(storedFileCount()).isEqualTo(filesBefore + 2);
        jobPostingService.getJob(job.getId(), null); // ilan detayı cache'e girer
        cache(CacheConfig.RECOMMENDED_JOBS).put(candidate.getId(), List.of()); // başka adayın öneri listesi
        sseNotificationService.subscribe(recruiter.getId());

        service.deleteAccount(principal(recruiter));

        assertThat(userRepository.existsById(recruiter.getId())).isFalse();
        assertThat(count("job_postings")).isZero();
        assertThat(count("applications")).isZero();
        assertThat(count("batch_uploads")).isZero();
        assertThat(count("batch_upload_items")).isZero();
        assertThat(storedFileCount()).isEqualTo(filesBefore);
        assertThat(cache(CacheConfig.JOB_DETAILS).get(job.getId())).isNull();
        assertThat(cache(CacheConfig.RECOMMENDED_JOBS).get(candidate.getId())).isNull(); // silinen ilan önerilmez
        assertThat(sseNotificationService.connectionCount(recruiter.getId())).isZero();
        // Başvuran adayın hesabı kalır
        assertThat(userRepository.existsById(candidate.getId())).isTrue();
    }

    private Long applyAndAnalyze() {
        Long id = applicationService.apply(principal(candidate), job.getId(), cvFile("cv.pdf", "1")).id();
        awaitAnalysisIdle();
        return id;
    }

    private Cache cache(String name) {
        return cacheManager.getCache(name);
    }

    private long count(String table) {
        Long value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
        return value == null ? 0 : value;
    }
}
