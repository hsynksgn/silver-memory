package com.example.aihire.service;

import com.example.aihire.entity.Application;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.BatchStatus;
import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.BatchUploadRepository;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sunucu yeniden başlatıldığında yarım kalan analizlerin ve batch dosyalarının sonuçlandırılması.
 */
class AnalysisRecoveryServiceIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private AnalysisRecoveryService recoveryService;
    @Autowired
    private ApplicationRepository applicationRepository;
    @Autowired
    private BatchUploadRepository batchUploadRepository;

    @Test
    @DisplayName("PROCESSING başvurular FAILED olur (deneme düşülmez); PENDING dosyalar sayılır ve batch biter")
    void recoversStuckWork() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        JobPosting job = saveJob(recruiter, "Java Developer", List.of("Java"));
        Long batchId = jdbcTemplate.queryForObject("""
                INSERT INTO batch_uploads (recruiter_id, job_id, total_files, status, consent_declared_at, created_at)
                VALUES (?, ?, 2, 'PROCESSING', now(), now()) RETURNING id
                """, Long.class, recruiter.getId(), job.getId());
        Long appId = jdbcTemplate.queryForObject("""
                INSERT INTO applications (job_id, batch_id, source, candidate_full_name, cv_file_key, cv_hash, cv_raw_text,
                                          talent_pool_consent, analysis_attempts, status, version, suspicious_score, applied_at)
                VALUES (?, ?, 'RECRUITER_UPLOAD', 'Aday', 'x.pdf', ?, 'metin', false, 1, 'PROCESSING', 0, false, now())
                RETURNING id
                """, Long.class, job.getId(), batchId, "d".repeat(64));
        jdbcTemplate.update("""
                INSERT INTO batch_upload_items (batch_id, file_name, status, application_id, created_at)
                VALUES (?, 'a.pdf', 'PENDING', ?, now()), (?, 'b.pdf', 'PENDING', NULL, now())
                """, batchId, appId, batchId);

        recoveryService.recoverInterruptedWork();

        Application app = applicationRepository.findById(appId).orElseThrow();
        assertThat(app.getStatus()).isEqualTo(ApplicationStatus.FAILED);
        assertThat(app.getErrorMessage()).isEqualTo(AnalysisRecoveryService.INTERRUPTED_MESSAGE);
        assertThat(app.getAnalysisAttempts()).isEqualTo(1);
        var batch = batchUploadRepository.findById(batchId).orElseThrow();
        assertThat(batch.getStatus()).isEqualTo(BatchStatus.COMPLETED_WITH_ERRORS);
        assertThat(batch.getFailedCount()).isEqualTo(2);
    }
}
