package com.example.aihire.service;

import com.example.aihire.dto.request.ApplicationSearchCriteria;
import com.example.aihire.dto.response.ApplicationEventPayload;
import com.example.aihire.dto.response.ApplicationResponse;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.AiOperation;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.SseEventType;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.AccessDeniedBusinessException;
import com.example.aihire.exception.BusinessRuleException;
import com.example.aihire.exception.DuplicateResourceException;
import com.example.aihire.exception.ExternalAiException;
import com.example.aihire.exception.InvalidStateTransitionException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.exception.UnsupportedFileTypeException;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import com.example.aihire.support.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Başvuru akışı uçtan uca (mock AI + gerçek veritabanı + gerçek async havuz):
 * başvuru → arka plan analizi → SSE; tekrar/kapalı ilan kuralları; durum makinesi; yeniden analiz; sahiplik.
 */
class ApplicationServiceIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private ApplicationService service;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private com.example.aihire.repository.BatchUploadItemRepository itemRepository;
    @Autowired
    private EmbeddingService embeddingService;
    @Autowired
    private PiiMaskingService piiMaskingService;
    @Autowired
    private BatchProgressTracker batchProgressTracker;
    @Autowired
    private CacheService cacheService;
    @Autowired
    private com.example.aihire.mapper.ApplicationMapper applicationMapper;
    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private User recruiter;
    private User candidate;
    private JobPosting job;

    @BeforeEach
    void setUp() {
        recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        candidate = saveUser("aday@example.com", UserRole.CANDIDATE, true);
        job = saveJob(recruiter, "Java Developer", List.of("Java", "Spring Boot", "PostgreSQL", "Docker", "Kubernetes"));
    }

    @Test
    @DisplayName("Başvuru PROCESSING döner; analiz arka planda biter, sonuçlar ve vektör yazılır, adaya SSE gider")
    void applyAndAnalyze() {
        ApplicationResponse response = service.apply(principal(candidate), job.getId(), cvFile("cv.pdf", "1"));

        assertThat(response.status()).isEqualTo(ApplicationStatus.PROCESSING);
        awaitAnalysisIdle();
        Application app = applicationRepository.findById(response.id()).orElseThrow();
        assertThat(app.getStatus()).isEqualTo(ApplicationStatus.ANALYZED);
        assertThat(app.getAiMatchScore()).isEqualTo(80); // mock: 5 yetkinliğin 4'ü CV'de
        assertThat(app.getCareerRoadmap()).hasSize(4);
        assertThat(app.getProjectVerificationQuestions()).hasSize(3);
        assertThat(app.getCvEmbedding()).hasSize(768);
        assertThat(app.getAnalysisAttempts()).isEqualTo(1);
        assertThat(app.getAiModelVersion()).isEqualTo("mock");
        assertThat(app.isTalentPoolConsent()).isTrue();
        assertThat(app.getCandidateEmail()).isEqualTo("aday@example.com");
        verify(sseNotificationService).send(eq(candidate.getId()), eq(SseEventType.APPLICATION_ANALYZED),
                argThat(p -> p instanceof ApplicationEventPayload e && e.aiMatchScore() == 80));
    }

    @Test
    @DisplayName("AI hatası: başvuru FAILED olur, kullanıcıya gösterilebilir mesaj yazılır, APPLICATION_FAILED gider")
    void aiFailure() {
        doThrow(new ExternalAiException("Yapay zekâ servisi şu anda yoğun. Lütfen daha sonra yeniden deneyin.", true, null))
                .when(geminiService).analyze(any(), any(), eq(AiOperation.CV_ANALYSIS));

        Long id = service.apply(principal(candidate), job.getId(), cvFile("cv.pdf", "1")).id();

        awaitAnalysisIdle();
        Application app = applicationRepository.findById(id).orElseThrow();
        assertThat(app.getStatus()).isEqualTo(ApplicationStatus.FAILED);
        assertThat(app.getErrorMessage()).contains("yoğun");
        assertThat(app.getAnalysisAttempts()).isEqualTo(1);
        verify(sseNotificationService).send(eq(candidate.getId()), eq(SseEventType.APPLICATION_FAILED), any());
    }

    @Test
    @DisplayName("Aynı ilana ikinci başvuru, aynı PDF'in başka adayca yüklenmesi ve kapalı ilan reddedilir; dosya diskte kalmaz")
    void applyRules() {
        MockMultipartFile file = cvFile("cv.pdf", "1");
        service.apply(principal(candidate), job.getId(), file);
        User other = saveUser("diger@example.com", UserRole.CANDIDATE, false);
        long filesBefore = storedFileCount();

        assertThatThrownBy(() -> service.apply(principal(candidate), job.getId(), cvFile("cv2.pdf", "2")))
                .isInstanceOf(DuplicateResourceException.class);
        assertThatThrownBy(() -> service.apply(principal(other), job.getId(), file))
                .isInstanceOf(DuplicateResourceException.class);
        job.setActive(false);
        jobPostingRepository.save(job);
        assertThatThrownBy(() -> service.apply(principal(other), job.getId(), cvFile("cv3.pdf", "3")))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(storedFileCount()).isEqualTo(filesBefore);
    }

    @Test
    @DisplayName("PDF olmayan dosya 415; İK başvuru yapamaz")
    void invalidInputs() {
        MockMultipartFile text = new MockMultipartFile("file", "cv.pdf", "application/pdf", "düz metin".getBytes());

        assertThatThrownBy(() -> service.apply(principal(candidate), job.getId(), text))
                .isInstanceOf(UnsupportedFileTypeException.class);
        assertThatThrownBy(() -> service.apply(principal(recruiter), job.getId(), cvFile("cv.pdf", "1")))
                .isInstanceOf(AccessDeniedBusinessException.class);
    }

    @Test
    @DisplayName("Durum makinesi: İK kararı, karar düzeltme, geri çekme ve geçersiz geçişler")
    void statusTransitions() {
        Long id = analyzedApplication();

        assertThat(service.updateStatus(id, principal(recruiter), ApplicationStatus.SHORTLISTED).status())
                .isEqualTo(ApplicationStatus.SHORTLISTED);
        assertThat(applicationRepository.findById(id).orElseThrow().getDecidedAt()).isNotNull();
        assertThat(service.updateStatus(id, principal(recruiter), ApplicationStatus.REJECTED).status())
                .isEqualTo(ApplicationStatus.REJECTED);
        // Karara bağlanmış başvuru geri çekilemez
        assertThatThrownBy(() -> service.withdraw(id, principal(candidate))).isInstanceOf(InvalidStateTransitionException.class);

        User other = saveUser("diger@example.com", UserRole.CANDIDATE, false);
        Long second = service.apply(principal(other), job.getId(), cvFile("cv.pdf", "2")).id();
        awaitAnalysisIdle();
        assertThat(service.withdraw(second, principal(other)).status()).isEqualTo(ApplicationStatus.WITHDRAWN);
        assertThatThrownBy(() -> service.updateStatus(second, principal(recruiter), ApplicationStatus.SHORTLISTED))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("Yeniden analiz: yalnızca FAILED, en fazla 3 deneme; İK da kendi ilanındaki başvuruyu gönderebilir")
    void reanalyze() {
        Long id = analyzedApplication();
        assertThatThrownBy(() -> service.reanalyze(id, principal(candidate))).isInstanceOf(InvalidStateTransitionException.class);

        jdbcTemplate.update("UPDATE applications SET status = 'FAILED', analysis_attempts = 1 WHERE id = ?", id);
        assertThat(service.reanalyze(id, principal(recruiter)).status()).isEqualTo(ApplicationStatus.PROCESSING);
        awaitAnalysisIdle();
        Application app = applicationRepository.findById(id).orElseThrow();
        assertThat(app.getStatus()).isEqualTo(ApplicationStatus.ANALYZED);
        assertThat(app.getAnalysisAttempts()).isEqualTo(2);

        jdbcTemplate.update("UPDATE applications SET status = 'FAILED', analysis_attempts = 3 WHERE id = ?", id);
        assertThatThrownBy(() -> service.reanalyze(id, principal(candidate))).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("Sahiplik: başka aday ve başka İK başvuruyu göremez (404); sahibi detay ve PDF'e erişir")
    void ownership() {
        Long id = analyzedApplication();
        User otherCandidate = saveUser("diger@example.com", UserRole.CANDIDATE, false);
        User otherRecruiter = saveUser("baska@example.com", UserRole.RECRUITER, false);

        assertThatThrownBy(() -> service.getDetail(id, principal(otherCandidate))).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.getDetail(id, principal(otherRecruiter))).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.downloadCv(id, principal(otherRecruiter))).isInstanceOf(ResourceNotFoundException.class);
        assertThat(service.getDetail(id, principal(recruiter)).careerRoadmap()).hasSize(4);
        assertThat(service.downloadCv(id, principal(candidate)).content()).startsWith("%PDF-".getBytes());
    }

    @Test
    @DisplayName("İK listesi yalnızca kendi ilanlarını kapsar; skor filtresi ve karşılaştırma matrisi")
    void recruiterListAndCompare() {
        Long id = analyzedApplication();
        User otherRecruiter = saveUser("baska@example.com", UserRole.RECRUITER, false);

        assertThat(service.search(principal(recruiter), new ApplicationSearchCriteria(job.getId(), null, 75, null),
                PageRequest.of(0, 10)).content()).extracting(ApplicationResponse::id).containsExactly(id);
        assertThat(service.search(principal(recruiter), new ApplicationSearchCriteria(null, null, 90, null),
                PageRequest.of(0, 10)).content()).isEmpty();
        assertThat(service.search(principal(otherRecruiter), new ApplicationSearchCriteria(job.getId(), null, null, null),
                PageRequest.of(0, 10)).content()).isEmpty();
        assertThat(service.compare(job.getId(), principal(recruiter))).hasSize(1);
        assertThat(service.myApplications(principal(candidate), PageRequest.of(0, 10)).content()).hasSize(1);
    }

    @Test
    @DisplayName("CV kontrolü ilan id ile rapor döner (ATS dahil) ve başvuru kaydı bırakmaz")
    void cvKontroluIlanIdIleRaporDonerVeKayitBirakmaz() {
        var report = service.cvCheck(principal(candidate), job.getId(), null, sampleCv());

        assertThat(report.verdict()).isNotBlank();
        assertThat(report.summary()).isNotBlank();
        assertThat(report.requirements()).isNotEmpty();
        assertThat(report.improvements()).isNotEmpty();
        assertThat(report.ats().checks()).hasSize(6);
        assertThat(report.ats().score()).isBetween(0, 100);
        assertThat(report.ats().keywords()).isNotEmpty();
        assertThat(applicationRepository.count()).isZero();
    }

    @Test
    @DisplayName("CV kontrolü yapıştırılan ilan metniyle çalışır")
    void cvKontroluIlanMetniyleCalisir() {
        var report = service.cvCheck(principal(candidate), null, "Java ve Docker bilen geliştirici arıyoruz.", sampleCv());

        assertThat(report.matchScore()).isBetween(0, 100);
        assertThat(report.ats().checks()).hasSize(6);
        assertThat(applicationRepository.count()).isZero();
    }

    @Test
    @DisplayName("CV kontrolünde ilan id ve ilan metni ikisi birden ya da hiçbiri verilirse 400")
    void cvKontroluIkiGirdiBirdenVeyaHicbiri400() {
        assertThatThrownBy(() -> service.cvCheck(principal(candidate), job.getId(), "metin", sampleCv()))
                .isInstanceOf(com.example.aihire.exception.BadRequestException.class)
                .hasMessage("İlan seçin ya da ilan metnini yapıştırın (ikisi birden olmaz).");
        assertThatThrownBy(() -> service.cvCheck(principal(candidate), null, null, sampleCv()))
                .isInstanceOf(com.example.aihire.exception.BadRequestException.class);
        assertThatThrownBy(() -> service.cvCheck(principal(candidate), null, "   ", sampleCv()))
                .isInstanceOf(com.example.aihire.exception.BadRequestException.class);
    }

    @Test
    @DisplayName("CV kontrolü kapalı ilanda 422 (başvuruyla aynı mesaj)")
    void cvKontroluKapaliIlan422() {
        job.setActive(false);
        jobPostingRepository.save(job);

        assertThatThrownBy(() -> service.cvCheck(principal(candidate), job.getId(), null, sampleCv()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Bu ilan başvuruya kapalı.");
    }

    @Test
    @DisplayName("CV kontrolü olmayan ilanda 404")
    void cvKontroluOlmayanIlan404() {
        assertThatThrownBy(() -> service.cvCheck(principal(candidate), 999_999L, null, sampleCv()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("CV kontrolü: modelin CV'de geçmeyen 'before' alıntısı boşaltılır, öneri kalır")
    void cvKontroluCvdeOlmayanAlintiyiBosaltir() {
        var ai = new com.example.aihire.dto.response.CvCheckAiResult("Orta", "Özet", 60,
                List.of(), List.of(), List.of(),
                List.of(),
                List.of(new com.example.aihire.dto.response.CvCheckAiResult.Improvement(
                                com.example.aihire.enums.ImprovementPriority.HIGH, "Uydurma", "Detay",
                                "CV'de hiç geçmeyen bir cümle", "Sipariş sistemini [%X] kat hızlandırdım."),
                        new com.example.aihire.dto.response.CvCheckAiResult.Improvement(
                                com.example.aihire.enums.ImprovementPriority.LOW, "Gerçek", "Detay",
                                "Deneyim:   4 YIL Java  ve Spring Boot", "Java ile 4 yıl.")),
                List.of());
        org.mockito.Mockito.doReturn(ai).when(geminiService).cvCheck(any(), any());

        var report = service.cvCheck(principal(candidate), job.getId(), null, sampleCv());

        assertThat(report.improvements().get(0).before()).isEmpty();
        assertThat(report.improvements().get(0).after()).isNotBlank();
        // CV'de (büyük/küçük harf ve boşluk farkıyla) geçen alıntı korunur
        assertThat(report.improvements().get(1).before()).isEqualTo("Deneyim:   4 YIL Java  ve Spring Boot");
    }

    @Test
    @DisplayName("CV kontrolü: modelin CV'de geçmeyen şart kanıtı (evidence) boşaltılır, gerçek alıntı korunur")
    void cvKontroluCvdeOlmayanKanitiBosaltir() {
        var ai = new com.example.aihire.dto.response.CvCheckAiResult("Orta", "Özet", 60,
                List.of(),
                List.of(new com.example.aihire.dto.response.CvCheckAiResult.RequirementCheck("Kubernetes",
                                com.example.aihire.enums.RequirementImportance.REQUIRED,
                                com.example.aihire.enums.RequirementStatus.MET,
                                "Kubernetes ile 3 yıl üretim ortamı yönettim", "Not"),
                        new com.example.aihire.dto.response.CvCheckAiResult.RequirementCheck("Java",
                                com.example.aihire.enums.RequirementImportance.REQUIRED,
                                com.example.aihire.enums.RequirementStatus.MET,
                                "Deneyim:   4 YIL Java  ve Spring Boot", "")),
                List.of(), List.of(), List.of(), List.of());
        org.mockito.Mockito.doReturn(ai).when(geminiService).cvCheck(any(), any());

        var report = service.cvCheck(principal(candidate), job.getId(), null, sampleCv());

        assertThat(report.requirements().get(0).evidence()).isEmpty();
        assertThat(report.requirements().get(0).note()).isEqualTo("Not");
        assertThat(report.requirements().get(1).evidence()).isEqualTo("Deneyim:   4 YIL Java  ve Spring Boot");
    }

    private MockMultipartFile sampleCv() {
        return new MockMultipartFile("file", "cv.pdf", "application/pdf", TestPdfs.pdf(1, TestPdfs.SAMPLE_CV));
    }

    @Test
    @DisplayName("Kuyruk doluysa (commit sonrası) başvuru PROCESSING'de asılı kalmaz: FAILED + 'yoğun' mesajı, deneme düşülmez")
    void busyQueueFailsImmediately() {
        Long id = analyzedApplication();
        jdbcTemplate.update("UPDATE applications SET status = 'PROCESSING' WHERE id = ?", id);
        AsyncAnalysisService rejecting = new AsyncAnalysisService(applicationRepository, itemRepository, geminiService,
                embeddingService, piiMaskingService, sseNotificationService, batchProgressTracker, cacheService,
                applicationMapper, transactionManager,
                task -> { throw new org.springframework.core.task.TaskRejectedException("kuyruk dolu"); }, java.time.Clock.systemUTC());

        // Gerçek akıştaki gibi: bir transaction içinde planlanır, commit sonrasında kuyruğa alınmaya çalışılır
        new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> rejecting.submitAfterCommit(id));

        Application app = applicationRepository.findById(id).orElseThrow();
        assertThat(app.getStatus()).isEqualTo(ApplicationStatus.FAILED);
        assertThat(app.getErrorMessage()).isEqualTo(AsyncAnalysisService.BUSY_MESSAGE);
        assertThat(app.getAnalysisAttempts()).isEqualTo(1);
    }

    @Test
    @DisplayName("Analiz sonucu yazılamazsa başvuru PROCESSING'de kalmaz: FAILED + 'kaydedilemedi' mesajı, yeniden analiz mümkün")
    void saveFailureFallsBackToFailed() {
        Long id = analyzedApplication();
        jdbcTemplate.update("UPDATE applications SET status = 'PROCESSING' WHERE id = ?", id);
        // Sonuç yazımı sırasında hata (veritabanı hatası yerine geçer)
        com.example.aihire.mapper.ApplicationMapper broken = org.mockito.Mockito.mock(com.example.aihire.mapper.ApplicationMapper.class);
        org.mockito.Mockito.when(broken.toRoadmapEntities(any())).thenThrow(new IllegalStateException("yazma hatası"));
        AsyncAnalysisService failingWrite = new AsyncAnalysisService(applicationRepository, itemRepository, geminiService,
                embeddingService, piiMaskingService, sseNotificationService, batchProgressTracker, cacheService,
                broken, transactionManager, Runnable::run, java.time.Clock.systemUTC());

        failingWrite.analyze(id);

        Application app = applicationRepository.findById(id).orElseThrow();
        assertThat(app.getStatus()).isEqualTo(ApplicationStatus.FAILED);
        assertThat(app.getErrorMessage()).isEqualTo(AsyncAnalysisService.SAVE_FAILED_MESSAGE);
        assertThat(app.getAnalysisAttempts()).isEqualTo(2);
        assertThat(service.reanalyze(id, principal(candidate)).status()).isEqualTo(ApplicationStatus.PROCESSING);
        awaitAnalysisIdle();
    }

    @Test
    @DisplayName("İK kararı durum ve karar zamanını tek güncellemede yazar (sürüm bir kez artar)")
    void decisionIsSingleUpdate() {
        Long id = analyzedApplication();
        long before = applicationRepository.findById(id).orElseThrow().getVersion();

        service.updateStatus(id, principal(recruiter), ApplicationStatus.SHORTLISTED);

        assertThat(applicationRepository.findById(id).orElseThrow().getVersion()).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("Başvuru listelerinde izin verilmeyen sıralama alanı 400; sıralama verilmezse en yeni başvuru önce")
    void sortWhitelist() {
        Long first = analyzedApplication();
        User other = saveUser("diger@example.com", UserRole.CANDIDATE, false);
        Long second = service.apply(principal(other), job.getId(), cvFile("cv.pdf", "2")).id();
        awaitAnalysisIdle();

        assertThatThrownBy(() -> service.search(principal(recruiter), null,
                PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("cvRawText"))))
                .isInstanceOf(com.example.aihire.exception.BadRequestException.class)
                .hasMessageContaining("cvRawText");
        assertThatThrownBy(() -> service.myApplications(principal(candidate),
                PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("job.recruiter.password"))))
                .isInstanceOf(com.example.aihire.exception.BadRequestException.class);
        assertThat(service.search(principal(recruiter), null, PageRequest.of(0, 10)).content())
                .extracting(ApplicationResponse::id).containsExactly(second, first);
        assertThat(service.search(principal(recruiter), null,
                PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("aiMatchScore"))).content()).hasSize(2);
    }

    private Long analyzedApplication() {
        Long id = service.apply(principal(candidate), job.getId(), cvFile("cv.pdf", "1")).id();
        awaitAnalysisIdle();
        assertThat(applicationRepository.findById(id).orElseThrow().getStatus()).isEqualTo(ApplicationStatus.ANALYZED);
        return id;
    }
}
