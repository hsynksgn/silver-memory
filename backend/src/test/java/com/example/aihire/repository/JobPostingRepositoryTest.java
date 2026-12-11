package com.example.aihire.repository;

import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.projection.JobSimilarity;
import com.example.aihire.support.AbstractRepositoryTest;
import com.example.aihire.support.TestData;
import com.example.aihire.util.VectorUtils;
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * JobPostingRepository testleri: jsonb eşlemesi, JOIN FETCH ve semantik ilan önerisi.
 */
class JobPostingRepositoryTest extends AbstractRepositoryTest {

    @Autowired
    private JobPostingRepository jobRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    private User recruiter;

    @BeforeEach
    void setUp() {
        recruiter = userRepository.save(TestData.user("ik@ornek.com", UserRole.RECRUITER));
    }

    @Test
    @DisplayName("Yetkinlik listesi jsonb olarak yazılır ve liste olarak geri okunur")
    void persistsRequiredSkillsAsJsonb() {
        Long id = jobRepository.saveAndFlush(TestData.job(recruiter, "Backend", TestData.axis(0))).getId();
        entityManager.clear();

        JobPosting found = jobRepository.findById(id).orElseThrow();

        assertThat(found.getRequiredSkills()).containsExactly("Java", "Spring Boot", "PostgreSQL");
        assertThat(found.isActive()).isTrue();
    }

    @Test
    @DisplayName("findWithRecruiterById, İK bilgisini aynı sorguda yükler (lazy proxy kalmaz)")
    void fetchesRecruiterEagerly() {
        Long id = jobRepository.saveAndFlush(TestData.job(recruiter, "Backend", TestData.axis(0))).getId();
        entityManager.clear();

        JobPosting found = jobRepository.findWithRecruiterById(id).orElseThrow();

        assertThat(Hibernate.isInitialized(found.getRecruiter())).isTrue();
        assertThat(found.getRecruiter().getEmail()).isEqualTo("ik@ornek.com");
    }

    @Test
    @DisplayName("Sahiplik kontrolü yalnızca ilanın kendi İK'sı için true döner")
    void checksOwnership() {
        User other = userRepository.save(TestData.user("baska@ornek.com", UserRole.RECRUITER));
        Long id = jobRepository.saveAndFlush(TestData.job(recruiter, "Backend", TestData.axis(0))).getId();

        assertThat(jobRepository.existsByIdAndRecruiterId(id, recruiter.getId())).isTrue();
        assertThat(jobRepository.existsByIdAndRecruiterId(id, other.getId())).isFalse();
    }

    @Test
    @DisplayName("Öneriler benzerliğe göre sıralanır; kapalı ve vektörsüz ilanlar dahil edilmez")
    void recommendsMostSimilarActiveJobs() {
        // Aday vektörü 0. eksen yönünde; ilanlar bu eksene farklı yakınlıkta
        JobPosting closest = jobRepository.save(TestData.job(recruiter, "En yakın", TestData.mix(0, 1, 0.9f)));
        JobPosting middle = jobRepository.save(TestData.job(recruiter, "Orta", TestData.mix(0, 1, 0.5f)));
        JobPosting unrelated = jobRepository.save(TestData.job(recruiter, "İlgisiz", TestData.axis(2)));

        JobPosting closedButIdentical = TestData.job(recruiter, "Kapalı", TestData.axis(0));
        closedButIdentical.setActive(false);
        jobRepository.save(closedButIdentical);

        jobRepository.save(TestData.job(recruiter, "Vektörsüz", null));
        jobRepository.flush();

        List<JobSimilarity> results = jobRepository.findMostSimilarActiveJobs(
                VectorUtils.toPgVector(TestData.axis(0)), 5);

        assertThat(results).extracting(JobSimilarity::getJobId)
                .containsExactly(closest.getId(), middle.getId(), unrelated.getId());
        // İlgisiz ilanın benzerliği 0'dır (dik vektörler)
        assertThat(results.get(2).getSimilarity()).isCloseTo(0.0, within(1e-6));
        // Benzerlikler azalan sırada olmalı
        assertThat(results.get(0).getSimilarity()).isGreaterThan(results.get(1).getSimilarity());
    }

    @Test
    @DisplayName("LIMIT parametresi sonuç sayısını sınırlar")
    void respectsLimit() {
        for (int i = 0; i < 4; i++) {
            jobRepository.save(TestData.job(recruiter, "İlan " + i, TestData.axis(i)));
        }
        jobRepository.flush();

        assertThat(jobRepository.findMostSimilarActiveJobs(VectorUtils.toPgVector(TestData.axis(0)), 2))
                .hasSize(2);
    }

    @Test
    @DisplayName("Deneyim yılı 0-40 aralığı dışında olamaz (chk_jobs_experience)")
    void rejectsInvalidExperience() {
        JobPosting job = TestData.job(recruiter, "Hatalı", TestData.axis(0));
        job.setMinExperienceYears(41);

        assertThatThrownBy(() -> jobRepository.saveAndFlush(job))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
