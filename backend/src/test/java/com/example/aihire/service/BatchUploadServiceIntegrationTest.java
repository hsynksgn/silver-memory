package com.example.aihire.service;

import com.example.aihire.dto.response.BatchProgressPayload;
import com.example.aihire.dto.response.BatchUploadResponse;
import com.example.aihire.dto.response.BatchUploadResponse.BatchItemResponse;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.BatchItemStatus;
import com.example.aihire.enums.BatchStatus;
import com.example.aihire.enums.SseEventType;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.BadRequestException;
import com.example.aihire.exception.BusinessRuleException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import com.example.aihire.support.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Toplu yükleme uçtan uca: dosya bazında sonuç (başarılı / okunamadı / tekrar), sayaçlar, SSE ilerlemesi,
 * aday adı/e-postasının CV'den çıkarılması ve İK yüklemelerinin havuz dışında kalması.
 */
class BatchUploadServiceIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private BatchUploadService service;
    @Autowired
    private ApplicationRepository applicationRepository;

    private User recruiter;
    private JobPosting job;

    @BeforeEach
    void setUp() {
        recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        job = saveJob(recruiter, "Java Developer", List.of("Java", "Spring Boot"));
    }

    @Test
    @DisplayName("3 dosya: biri analiz edilir, biri PDF değil, biri aynı PDF'in tekrarı; batch hatalarla tamamlanır")
    void mixedBatch() {
        byte[] cv = TestPdfs.pdf(1, TestPdfs.SAMPLE_CV);
        List<MultipartFile> files = List.of(
                file("C:\\Belgeler\\ayse_yilmaz.pdf", cv),
                file("notlar.pdf", "PDF değil".getBytes()),
                file("kopya.pdf", cv));

        BatchUploadResponse accepted = service.upload(principal(recruiter), job.getId(), files, true);

        assertThat(accepted.status()).isEqualTo(BatchStatus.PROCESSING);
        assertThat(accepted.items()).extracting(BatchItemResponse::itemStatus).containsOnly(BatchItemStatus.PENDING);
        awaitAnalysisIdle();

        BatchUploadResponse done = service.getBatch(accepted.batchId(), principal(recruiter));
        assertThat(done.status()).isEqualTo(BatchStatus.COMPLETED_WITH_ERRORS);
        assertThat(done.finishedAt()).isNotNull();
        assertThat(List.of(done.completedCount(), done.failedCount(), done.duplicateCount())).containsExactly(1, 1, 1);
        assertThat(done.items()).extracting(BatchItemResponse::fileName)
                .containsExactly("ayse_yilmaz.pdf", "notlar.pdf", "kopya.pdf");

        BatchItemResponse analyzed = done.items().stream().filter(i -> i.applicationId() != null).findFirst().orElseThrow();
        assertThat(analyzed.status()).isEqualTo(ApplicationStatus.ANALYZED);
        assertThat(analyzed.candidateFullName()).isEqualTo("Ayse Yilmaz"); // CV'den (mock AI)
        assertThat(done.items().get(1).errorMessage()).contains("PDF");
        assertThat(done.items()).extracting(BatchItemResponse::itemStatus)
                .containsExactlyInAnyOrder(BatchItemStatus.PROCESSED, BatchItemStatus.FAILED, BatchItemStatus.DUPLICATE);

        Application app = applicationRepository.findById(analyzed.applicationId()).orElseThrow();
        assertThat(app.getSource()).isEqualTo(ApplicationSource.RECRUITER_UPLOAD);
        assertThat(app.getCandidate()).isNull();
        assertThat(app.getCandidateEmail()).isEqualTo("ayse@example.com");
        assertThat(app.isTalentPoolConsent()).isFalse();

        verify(sseNotificationService, times(3)).send(eq(recruiter.getId()), eq(SseEventType.BATCH_PROGRESS), argThat(p -> true));
        verify(sseNotificationService, times(1)).send(eq(recruiter.getId()), eq(SseEventType.BATCH_COMPLETED),
                argThat(p -> p instanceof BatchProgressPayload b && b.total() == 3 && b.duplicate() == 1));
    }

    @Test
    @DisplayName("Tüm dosyalar başarılıysa durum COMPLETED")
    void successfulBatch() {
        BatchUploadResponse accepted = service.upload(principal(recruiter), job.getId(),
                List.of(file("a.pdf", TestPdfs.pdf(1, TestPdfs.SAMPLE_CV + "\nA")),
                        file("b.pdf", TestPdfs.pdf(1, TestPdfs.SAMPLE_CV + "\nB"))), true);

        awaitAnalysisIdle();
        BatchUploadResponse done = service.getBatch(accepted.batchId(), principal(recruiter));
        assertThat(done.status()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(done.completedCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Rıza beyanı, dosya sayısı, ilan sahipliği ve kapalı ilan kontrolleri; başkasının batch'i 404")
    void validation() {
        User other = saveUser("baska@example.com", UserRole.RECRUITER, false);
        List<MultipartFile> one = List.of(file("a.pdf", TestPdfs.pdf(1, TestPdfs.SAMPLE_CV)));

        assertThatThrownBy(() -> service.upload(principal(recruiter), job.getId(), one, false))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.upload(principal(recruiter), job.getId(), List.of(), true))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.upload(principal(recruiter), job.getId(),
                Collections.nCopies(16, one.getFirst()), true)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.upload(principal(other), job.getId(), one, true))
                .isInstanceOf(ResourceNotFoundException.class);

        BatchUploadResponse accepted = service.upload(principal(recruiter), job.getId(), one, true);
        awaitAnalysisIdle();
        assertThatThrownBy(() -> service.getBatch(accepted.batchId(), principal(other)))
                .isInstanceOf(ResourceNotFoundException.class);

        job.setActive(false);
        jobPostingRepository.save(job);
        assertThatThrownBy(() -> service.upload(principal(recruiter), job.getId(), one, true))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @DisplayName("Tekrar olmayan bir veritabanı kısıt ihlali dosyayı DUPLICATE değil FAILED yapar")
    void nonDuplicateConstraintViolationIsFailure() {
        // Kayıt sırasında başka bir kısıt ihlalini taklit eden geçici CHECK; testten sonra kaldırılır
        jdbcTemplate.execute("ALTER TABLE applications ADD CONSTRAINT test_reject_name CHECK (candidate_full_name <> 'reddedilen')");
        try {
            long filesBefore = storedFileCount();
            BatchUploadResponse accepted = service.upload(principal(recruiter), job.getId(),
                    List.of(file("reddedilen.pdf", TestPdfs.pdf(1, TestPdfs.SAMPLE_CV))), true);
            awaitAnalysisIdle();

            BatchUploadResponse done = service.getBatch(accepted.batchId(), principal(recruiter));
            assertThat(done.items()).extracting(BatchItemResponse::itemStatus).containsExactly(BatchItemStatus.FAILED);
            assertThat(List.of(done.completedCount(), done.failedCount(), done.duplicateCount())).containsExactly(0, 1, 0);
            assertThat(applicationRepository.count()).isZero();
            assertThat(storedFileCount()).isEqualTo(filesBefore); // geri alınan kaydın dosyası silinir
        } finally {
            jdbcTemplate.execute("ALTER TABLE applications DROP CONSTRAINT test_reject_name");
        }
    }

    @Test
    @DisplayName("Dosya adı yalnızca gösterim için temizlenir; geçici aday adı dosya adından türetilir")
    void fileNameHelpers() {
        assertThat(BatchUploadService.safeFileName("../../etc/passwd", 1)).isEqualTo("passwd");
        assertThat(BatchUploadService.safeFileName("C:\\x\\cv.pdf", 1)).isEqualTo("cv.pdf");
        assertThat(BatchUploadService.safeFileName(null, 3)).isEqualTo("dosya-3.pdf");
        assertThat(BatchUploadService.safeFileName("a".repeat(300), 1)).hasSize(255);
        assertThat(BatchUploadService.displayName("ayse_yilmaz-cv.PDF")).isEqualTo("ayse yilmaz cv");
    }

    private static MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("files", name, "application/pdf", content);
    }
}
