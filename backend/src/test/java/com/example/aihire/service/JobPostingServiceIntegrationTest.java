package com.example.aihire.service;

import com.example.aihire.dto.request.CreateJobRequest;
import com.example.aihire.dto.request.JobSearchCriteria;
import com.example.aihire.dto.request.UpdateJobRequest;
import com.example.aihire.dto.response.JobPostingResponse;
import com.example.aihire.dto.response.JobStatsResponse;
import com.example.aihire.dto.response.RecruiterJobResponse;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.AccessDeniedBusinessException;
import com.example.aihire.exception.BadRequestException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * İlan servisi: arka plan embedding, sahiplik, kapalı ilan görünürlüğü, cache temizliği, filtreler, istatistik.
 */
class JobPostingServiceIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private JobPostingService service;
    @Autowired
    private JobEmbeddingService jobEmbeddingService;

    @Test
    @DisplayName("İlan oluşturulunca embedding arka planda üretilir")
    void createGeneratesEmbeddingInBackground() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);

        JobPostingResponse created = service.create(principal(recruiter), createRequest("Java Developer"));

        awaitAnalysisIdle();
        assertThat(jobPostingRepository.findById(created.id()).orElseThrow().getEmbedding()).hasSize(768);
        assertThat(created.recruiterId()).isEqualTo(recruiter.getId());
    }

    @Test
    @DisplayName("Aday ilan açamaz; başka İK'nın ilanı güncellenemez (404)")
    void ownership() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        User other = saveUser("baska@example.com", UserRole.RECRUITER, false);
        User candidate = saveUser("aday@example.com", UserRole.CANDIDATE, false);
        JobPosting job = saveJob(recruiter, "Java Developer", List.of("Java"));

        assertThatThrownBy(() -> service.create(principal(candidate), createRequest("X")))
                .isInstanceOf(AccessDeniedBusinessException.class);
        assertThatThrownBy(() -> service.update(job.getId(), principal(other), updateRequest("Hack")))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.stats(job.getId(), principal(other)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Güncelleme: cache temizlenir (yeni başlık görünür), embedding yeni metinle yeniden üretilir")
    void updateEvictsCacheAndRefreshesEmbedding() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        JobPostingResponse created = service.create(principal(recruiter), createRequest("Java Developer"));
        awaitAnalysisIdle();
        float[] before = jobPostingRepository.findById(created.id()).orElseThrow().getEmbedding();
        assertThat(service.getJob(created.id(), null).title()).isEqualTo("Java Developer"); // cache doldu

        service.update(created.id(), principal(recruiter), updateRequest("Flutter Developer"));

        assertThat(service.getJob(created.id(), null).title()).isEqualTo("Flutter Developer");
        awaitAnalysisIdle();
        float[] after = jobPostingRepository.findById(created.id()).orElseThrow().getEmbedding();
        assertThat(after).hasSize(768).isNotEqualTo(before);
    }

    @Test
    @DisplayName("Kapalı ilanı yalnızca sahibi görür; kapatma closedAt'i doldurur, yeniden açma temizler")
    void closedJobVisibility() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        User other = saveUser("baska@example.com", UserRole.RECRUITER, false);
        JobPosting job = saveJob(recruiter, "Java Developer", List.of("Java"));
        service.getJob(job.getId(), null); // açıkken cache'e girer

        JobPostingResponse closed = service.updateStatus(job.getId(), principal(recruiter), false);

        assertThat(closed.closedAt()).isNotNull();
        assertThatThrownBy(() -> service.getJob(job.getId(), null)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.getJob(job.getId(), principal(other))).isInstanceOf(ResourceNotFoundException.class);
        assertThat(service.getJob(job.getId(), principal(recruiter)).active()).isFalse();
        assertThat(service.updateStatus(job.getId(), principal(recruiter), true).closedAt()).isNull();
    }

    @Test
    @DisplayName("Filtreler: başlık/şirket içerir, yetkinlik tam eşleşir (Java ≠ JavaScript), deneyim, kapalılar hariç, % kaçırılır")
    void searchFilters() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        JobPosting java = saveJob(recruiter, "Kıdemli Java Developer", List.of("Java", "Spring Boot"));
        java.setMinExperienceYears(5);
        jobPostingRepository.save(java);
        saveJob(recruiter, "Frontend Developer", List.of("JavaScript", "React"));
        JobPosting closed = saveJob(recruiter, "Java Stajyer", List.of("Java"));
        closed.setActive(false);
        jobPostingRepository.save(closed);

        assertThat(titles(new JobSearchCriteria("java", null, null, null))).containsExactly("Kıdemli Java Developer");
        assertThat(titles(new JobSearchCriteria(null, null, "JAVA", null))).containsExactly("Kıdemli Java Developer");
        assertThat(titles(new JobSearchCriteria(null, null, "javascript", null))).containsExactly("Frontend Developer");
        assertThat(titles(new JobSearchCriteria(null, "örnek", null, 3))).containsExactly("Frontend Developer");
        assertThat(titles(new JobSearchCriteria("%", null, null, null))).isEmpty();
        assertThat(titles(null)).hasSize(2);
    }

    @Test
    @DisplayName("İK'nın ilanları başvuru sayılarıyla; istatistik durum dağılımı, ortalama ve histogram")
    void myJobsAndStats() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        JobPosting job = saveJob(recruiter, "Java Developer", List.of("Java"));
        saveJob(recruiter, "Boş İlan", List.of("Go"));
        insertApplication(job, "a".repeat(64), ApplicationStatus.ANALYZED, 80);
        insertApplication(job, "b".repeat(64), ApplicationStatus.ANALYZED, 30);
        insertApplication(job, "c".repeat(64), ApplicationStatus.FAILED, null);

        List<RecruiterJobResponse> mine = service.myJobs(principal(recruiter), PageRequest.of(0, 10, Sort.by("id"))).content();
        assertThat(mine).extracting(RecruiterJobResponse::applicationCount).containsExactly(3L, 0L);

        JobStatsResponse stats = service.stats(job.getId(), principal(recruiter));
        assertThat(stats.totalApplications()).isEqualTo(3);
        assertThat(stats.countsByStatus()).containsEntry(ApplicationStatus.ANALYZED, 2L)
                .containsEntry(ApplicationStatus.FAILED, 1L).containsEntry(ApplicationStatus.WITHDRAWN, 0L);
        assertThat(stats.averageScore()).isEqualTo(55.0);
        assertThat(stats.scoreDistribution()).containsExactly(
                java.util.Map.entry("0-24", 0L), java.util.Map.entry("25-49", 1L),
                java.util.Map.entry("50-74", 0L), java.util.Map.entry("75-100", 1L));
    }

    @Test
    @DisplayName("Telafi işi embedding'i boş kalan ilanları tamamlar")
    void backfill() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        JobPosting job = saveJob(recruiter, "Java Developer", List.of("Java"));

        jobEmbeddingService.backfillMissing();

        awaitAnalysisIdle();
        assertThat(jobPostingRepository.findById(job.getId()).orElseThrow().getEmbedding()).isNotNull();
    }

    private List<String> titles(JobSearchCriteria criteria) {
        return service.search(criteria, PageRequest.of(0, 20, Sort.by("id"))).content().stream()
                .map(JobPostingResponse::title).toList();
    }

    @Test
    @DisplayName("İlan listelerinde gizli kolona veya bilinmeyen alana göre sıralama 400")
    void sortWhitelist() {
        User recruiter = saveUser("ik2@example.com", UserRole.RECRUITER, false);
        saveJob(recruiter, "Java", List.of("Java"));

        assertThatThrownBy(() -> service.search(null, PageRequest.of(0, 10, Sort.by("recruiter.password"))))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.myJobs(principal(recruiter), PageRequest.of(0, 10, Sort.by("yok"))))
                .isInstanceOf(BadRequestException.class);
        assertThat(service.search(null, PageRequest.of(0, 10, Sort.by("title"))).content()).hasSize(1);
    }

    private void insertApplication(JobPosting job, String hash, ApplicationStatus status, Integer score) {
        jdbcTemplate.update("""
                INSERT INTO applications (job_id, source, candidate_full_name, cv_file_key, cv_hash, cv_raw_text,
                                          talent_pool_consent, ai_match_score, analysis_attempts, status, version,
                                          suspicious_score, applied_at)
                VALUES (?, 'RECRUITER_UPLOAD', 'Aday', 'x.pdf', ?, 'metin', false, ?, 1, ?, 0, false, now())
                """, job.getId(), hash, score, status.name());
    }

    private static CreateJobRequest createRequest(String title) {
        return new CreateJobRequest(title, "Örnek A.Ş.", "Backend geliştirici arıyoruz.", List.of("Java", "Spring Boot"), 2);
    }

    private static UpdateJobRequest updateRequest(String title) {
        return new UpdateJobRequest(title, "Örnek A.Ş.", "Mobil geliştirici arıyoruz.", List.of("Flutter", "Dart"), 1);
    }
}
