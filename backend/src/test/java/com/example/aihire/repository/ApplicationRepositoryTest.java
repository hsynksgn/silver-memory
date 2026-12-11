package com.example.aihire.repository;

import com.example.aihire.dto.request.ApplicationSearchCriteria;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.entity.json.RoadmapWeek;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.projection.StatusCount;
import com.example.aihire.repository.projection.TalentPoolMatch;
import com.example.aihire.specification.ApplicationSpecification;
import com.example.aihire.support.AbstractRepositoryTest;
import com.example.aihire.support.TestData;
import com.example.aihire.util.SortWhitelist;
import com.example.aihire.util.VectorUtils;
import jakarta.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * ApplicationRepository testleri: veritabanı kısıtları, jsonb alanları,
 * karşılaştırma/istatistik sorguları ve yetenek havuzu araması.
 */
class ApplicationRepositoryTest extends AbstractRepositoryTest {

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private JobPostingRepository jobRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    private User recruiter;
    private JobPosting job;

    @BeforeEach
    void setUp() {
        recruiter = userRepository.save(TestData.user("ik@ornek.com", UserRole.RECRUITER));
        job = jobRepository.save(TestData.job(recruiter, "Backend", TestData.axis(0)));
    }

    // =====================================================================
    // Veritabanı kısıtları
    // =====================================================================
    @Nested
    @DisplayName("Veritabanı kısıtları")
    class Constraints {

        @Test
        @DisplayName("Aynı aday aynı ilana iki kez başvuramaz (uk_candidate_job)")
        void candidateCannotApplyTwice() {
            User candidate = userRepository.save(TestData.user("aday@ornek.com", UserRole.CANDIDATE));
            applicationRepository.saveAndFlush(TestData.selfApplication(job, candidate, TestData.hash('a'), null));

            assertThatThrownBy(() -> applicationRepository.saveAndFlush(
                    TestData.selfApplication(job, candidate, TestData.hash('b'), null)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("İK yüklemelerinde aday boş olduğu için aynı ilana birden çok CV eklenebilir")
        void recruiterUploadsWithoutCandidateAreAllowed() {
            applicationRepository.saveAndFlush(TestData.recruiterUpload(job, TestData.hash('a'), null));
            applicationRepository.saveAndFlush(TestData.recruiterUpload(job, TestData.hash('b'), null));

            assertThat(applicationRepository.count()).isEqualTo(2);
        }

        @Test
        @DisplayName("Aynı PDF (aynı hash) aynı ilana ikinci kez eklenemez (uk_job_cv_hash)")
        void samePdfCannotBeUploadedTwiceToSameJob() {
            applicationRepository.saveAndFlush(TestData.recruiterUpload(job, TestData.hash('a'), null));

            assertThat(applicationRepository.existsByJobIdAndCvHash(job.getId(), TestData.hash('a'))).isTrue();
            assertThatThrownBy(() -> applicationRepository.saveAndFlush(
                    TestData.recruiterUpload(job, TestData.hash('a'), null)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("Aynı PDF farklı bir ilana yüklenebilir")
        void samePdfCanGoToDifferentJob() {
            JobPosting otherJob = jobRepository.save(TestData.job(recruiter, "Frontend", TestData.axis(1)));
            applicationRepository.saveAndFlush(TestData.recruiterUpload(job, TestData.hash('a'), null));
            applicationRepository.saveAndFlush(TestData.recruiterUpload(otherJob, TestData.hash('a'), null));

            assertThat(applicationRepository.count()).isEqualTo(2);
        }

        @Test
        @DisplayName("SELF_APPLIED başvuruda aday zorunludur (chk_source_candidate)")
        void selfAppliedRequiresCandidate() {
            User candidate = userRepository.save(TestData.user("aday@ornek.com", UserRole.CANDIDATE));
            Application app = TestData.selfApplication(job, candidate, TestData.hash('a'), null);
            app.setCandidate(null);

            assertThatThrownBy(() -> applicationRepository.saveAndFlush(app))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("İK yüklemesi yetenek havuzu rızası taşıyamaz (chk_upload_no_pool)")
        void recruiterUploadCannotHavePoolConsent() {
            Application app = TestData.recruiterUpload(job, TestData.hash('a'), null);
            app.setTalentPoolConsent(true);

            assertThatThrownBy(() -> applicationRepository.saveAndFlush(app))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("Skor 0-100 aralığı dışında olamaz (chk_app_score)")
        void scoreMustBeInRange() {
            Application app = TestData.recruiterUpload(job, TestData.hash('a'), null);
            app.setAiMatchScore(101);

            assertThatThrownBy(() -> applicationRepository.saveAndFlush(app))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    // =====================================================================
    // jsonb alanları ve yükleme
    // =====================================================================
    @Test
    @DisplayName("AI analiz sonuçları (liste ve yol haritası) jsonb olarak yazılıp aynen okunur")
    void persistsAiResultsAsJsonb() {
        Application app = TestData.recruiterUpload(job, TestData.hash('a'), null);
        app.setAiMatchScore(78);
        app.setAiStrengths(List.of("Spring Boot deneyimi", "Temiz kod"));
        app.setAiMissingSkills(List.of("Docker"));
        app.setProjectVerificationQuestions(List.of("Soru 1", "Soru 2", "Soru 3"));
        app.setCareerRoadmap(List.of(
                new RoadmapWeek(1, "Docker temelleri", "Dockerfile yaz", "Çalışan imaj"),
                new RoadmapWeek(2, "Compose", "Çok servisli yapı kur", "docker-compose.yml")));
        Long id = applicationRepository.saveAndFlush(app).getId();
        entityManager.clear();

        Application found = applicationRepository.findById(id).orElseThrow();

        assertThat(found.getAiStrengths()).containsExactly("Spring Boot deneyimi", "Temiz kod");
        assertThat(found.getAiMissingSkills()).containsExactly("Docker");
        assertThat(found.getProjectVerificationQuestions()).hasSize(3);
        assertThat(found.getCareerRoadmap()).hasSize(2);
        assertThat(found.getCareerRoadmap().get(0))
                .isEqualTo(new RoadmapWeek(1, "Docker temelleri", "Dockerfile yaz", "Çalışan imaj"));
        assertThat(found.getVersion()).isZero(); // ilk kayıtta optimistic lock sürümü 0
    }

    @Test
    @DisplayName("findDetailById ilanı, İK'yı ve adayı tek sorguda yükler")
    void detailQueryFetchesAssociations() {
        User candidate = userRepository.save(TestData.user("aday@ornek.com", UserRole.CANDIDATE));
        Long id = applicationRepository.saveAndFlush(
                TestData.selfApplication(job, candidate, TestData.hash('a'), null)).getId();
        entityManager.clear();

        Application found = applicationRepository.findDetailById(id).orElseThrow();

        assertThat(Hibernate.isInitialized(found.getJob())).isTrue();
        assertThat(Hibernate.isInitialized(found.getJob().getRecruiter())).isTrue();
        assertThat(Hibernate.isInitialized(found.getCandidate())).isTrue();
    }

    @Test
    @DisplayName("Adayın başvuruları sayfalı gelir ve ilan bilgisi yüklenmiş olur")
    void findsCandidateApplicationsWithJob() {
        User candidate = userRepository.save(TestData.user("aday@ornek.com", UserRole.CANDIDATE));
        applicationRepository.saveAndFlush(TestData.selfApplication(job, candidate, TestData.hash('a'), null));
        entityManager.clear();

        var page = applicationRepository.findByCandidateId(candidate.getId(), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(Hibernate.isInitialized(page.getContent().get(0).getJob())).isTrue();
        assertThat(applicationRepository.existsByCandidateIdAndJobId(candidate.getId(), job.getId())).isTrue();
    }

    // =====================================================================
    // Karşılaştırma ve istatistik
    // =====================================================================
    @Test
    @DisplayName("Karşılaştırma listesi skora göre azalan sıralanır, istenmeyen durumlar dışarıda kalır")
    void comparisonOrderedByScore() {
        Application low = scored(TestData.hash('a'), 40, ApplicationStatus.ANALYZED);
        Application high = scored(TestData.hash('b'), 90, ApplicationStatus.SHORTLISTED);
        Application mid = scored(TestData.hash('c'), 70, ApplicationStatus.ANALYZED);
        scored(TestData.hash('d'), 95, ApplicationStatus.REJECTED); // filtre dışı
        applicationRepository.flush();

        List<Application> result = applicationRepository.findForComparison(
                job.getId(), EnumSet.of(ApplicationStatus.ANALYZED, ApplicationStatus.SHORTLISTED));

        assertThat(result).extracting(Application::getId)
                .containsExactly(high.getId(), mid.getId(), low.getId());
    }

    @Test
    @DisplayName("İK listesi puana göre azalan: skorsuz başvurular sona, eşit puanlar id sırasıyla (SortWhitelist)")
    void recruiterSearchByScorePutsNullsLastAndBreaksTies() {
        Application tieFirst = scored(TestData.hash('a'), 80, ApplicationStatus.ANALYZED);
        Application processing = applicationRepository.save(TestData.recruiterUpload(job, TestData.hash('b'), null));
        Application top = scored(TestData.hash('c'), 95, ApplicationStatus.ANALYZED);
        Application tieSecond = scored(TestData.hash('d'), 80, ApplicationStatus.SHORTLISTED);
        applicationRepository.flush();

        Pageable pageable = SortWhitelist.apply(PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "aiMatchScore")),
                SortWhitelist.APPLICATION_FIELDS, SortWhitelist.APPLICATION_DEFAULT);
        List<Application> result = applicationRepository.findAll(ApplicationSpecification.forRecruiter(recruiter.getId(),
                new ApplicationSearchCriteria(job.getId(), null, null, null)), pageable).getContent();

        assertThat(result).extracting(Application::getId)
                .containsExactly(top.getId(), tieFirst.getId(), tieSecond.getId(), processing.getId());
    }

    @Test
    @DisplayName("İstatistik: durum bazında sayılar ve ortalama skor doğru hesaplanır")
    void statisticsAreCorrect() {
        scored(TestData.hash('a'), 60, ApplicationStatus.ANALYZED);
        scored(TestData.hash('b'), 80, ApplicationStatus.ANALYZED);
        scored(TestData.hash('c'), 100, ApplicationStatus.SHORTLISTED);
        Application processing = TestData.recruiterUpload(job, TestData.hash('d'), null);
        processing.setStatus(ApplicationStatus.PROCESSING); // skoru yok, ortalamaya katılmaz
        applicationRepository.saveAndFlush(processing);

        Map<ApplicationStatus, Long> counts = applicationRepository.countByStatusForJob(job.getId()).stream()
                .collect(Collectors.toMap(StatusCount::getStatus, StatusCount::getCount));

        assertThat(counts).containsEntry(ApplicationStatus.ANALYZED, 2L)
                .containsEntry(ApplicationStatus.SHORTLISTED, 1L)
                .containsEntry(ApplicationStatus.PROCESSING, 1L)
                .hasSize(3);
        assertThat(applicationRepository.averageScoreForJob(job.getId())).isCloseTo(80.0, within(1e-9));
    }

    // =====================================================================
    // Yetenek havuzu araması
    // =====================================================================
    @Nested
    @DisplayName("Yetenek havuzu araması")
    class TalentPool {

        private JobPosting searchJob;

        @BeforeEach
        void createSearchJob() {
            // Aramayı yapan yeni ilan; vektörü 0. eksen yönünde
            searchJob = jobRepository.save(TestData.job(recruiter, "Yeni ilan", TestData.axis(0)));
        }

        @Test
        @DisplayName("Yalnızca rıza vermiş adaylar listelenir; İK yüklemeleri hiç gelmez")
        void onlyConsentingCandidates() {
            User consenting = userRepository.save(TestData.candidateWithPoolConsent("evet@ornek.com"));
            User notConsenting = userRepository.save(TestData.user("hayir@ornek.com", UserRole.CANDIDATE));
            applicationRepository.save(TestData.selfApplication(job, consenting, TestData.hash('a'), TestData.mix(0, 1, 0.7f)));
            applicationRepository.save(TestData.selfApplication(job, notConsenting, TestData.hash('b'), TestData.axis(0)));
            applicationRepository.save(TestData.recruiterUpload(job, TestData.hash('c'), TestData.axis(0)));
            applicationRepository.flush();

            List<TalentPoolMatch> matches = search();

            assertThat(matches).extracting(TalentPoolMatch::getCandidateId).containsExactly(consenting.getId());
        }

        @Test
        @DisplayName("Birden çok başvurusu olan aday bir kez listelenir, en yakın başvurusuyla")
        void eachCandidateOnceWithBestApplication() {
            User candidate = userRepository.save(TestData.candidateWithPoolConsent("aday@ornek.com"));
            JobPosting job2 = jobRepository.save(TestData.job(recruiter, "İkinci", TestData.axis(1)));
            applicationRepository.save(TestData.selfApplication(job, candidate, TestData.hash('a'), TestData.mix(0, 1, 0.3f)));
            Application best = applicationRepository.save(
                    TestData.selfApplication(job2, candidate, TestData.hash('b'), TestData.mix(0, 1, 0.9f)));
            applicationRepository.flush();

            List<TalentPoolMatch> matches = search();

            assertThat(matches).hasSize(1);
            assertThat(matches.get(0).getApplicationId()).isEqualTo(best.getId());
        }

        @Test
        @DisplayName("Sonuçlar benzerliğe göre azalan sıralanır")
        void orderedBySimilarity() {
            User near = userRepository.save(TestData.candidateWithPoolConsent("yakin@ornek.com"));
            User far = userRepository.save(TestData.candidateWithPoolConsent("uzak@ornek.com"));
            // id sırası ile benzerlik sırası ters olsun ki sıralamanın gerçekten benzerliğe göre olduğu görülsün
            applicationRepository.save(TestData.selfApplication(job, far, TestData.hash('a'), TestData.mix(0, 1, 0.2f)));
            applicationRepository.save(TestData.selfApplication(job, near, TestData.hash('b'), TestData.mix(0, 1, 0.95f)));
            applicationRepository.flush();

            List<TalentPoolMatch> matches = search();

            assertThat(matches).extracting(TalentPoolMatch::getCandidateId).containsExactly(near.getId(), far.getId());
            assertThat(matches.get(0).getSimilarity()).isGreaterThan(matches.get(1).getSimilarity());
        }

        @Test
        @DisplayName("Geri çekilmiş başvurular ve aranan ilanın kendi başvuruları hariç tutulur")
        void excludesWithdrawnAndSameJob() {
            User withdrawn = userRepository.save(TestData.candidateWithPoolConsent("cekti@ornek.com"));
            User sameJob = userRepository.save(TestData.candidateWithPoolConsent("ayni@ornek.com"));
            Application w = TestData.selfApplication(job, withdrawn, TestData.hash('a'), TestData.axis(0));
            w.setStatus(ApplicationStatus.WITHDRAWN);
            applicationRepository.save(w);
            applicationRepository.save(TestData.selfApplication(searchJob, sameJob, TestData.hash('b'), TestData.axis(0)));
            applicationRepository.flush();

            assertThat(search()).isEmpty();
        }

        private List<TalentPoolMatch> search() {
            return applicationRepository.findTalentPoolMatches(
                    VectorUtils.toPgVector(searchJob.getEmbedding()), searchJob.getId(), 20);
        }
    }

    /** Verilen skor ve durumla bir İK yüklemesi kaydeder. */
    private Application scored(String hash, int score, ApplicationStatus status) {
        Application app = TestData.recruiterUpload(job, hash, null);
        app.setAiMatchScore(score);
        app.setStatus(status);
        return applicationRepository.save(app);
    }
}
