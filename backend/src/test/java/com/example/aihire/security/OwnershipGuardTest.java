package com.example.aihire.security;

import com.example.aihire.entity.Application;
import com.example.aihire.entity.BatchUpload;
import com.example.aihire.entity.InterviewSession;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.BatchUploadRepository;
import com.example.aihire.repository.InterviewSessionRepository;
import com.example.aihire.repository.JobPostingRepository;
import com.example.aihire.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static com.example.aihire.support.SecurityTestData.candidate;
import static com.example.aihire.support.SecurityTestData.recruiter;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * OwnershipGuard birim testleri (spesifikasyon Bölüm 7 yetkilendirme matrisi).
 * Kurallar: sahip erişir; başkası, yanlış rol veya olmayan kayıt aynı 404 mesajını alır.
 */
class OwnershipGuardTest {

    private static final long RECRUITER_ID = 10L;
    private static final long OTHER_RECRUITER_ID = 11L;
    private static final long CANDIDATE_ID = 20L;
    private static final long OTHER_CANDIDATE_ID = 21L;

    private final JobPostingRepository jobs = mock(JobPostingRepository.class);
    private final ApplicationRepository applications = mock(ApplicationRepository.class);
    private final InterviewSessionRepository sessions = mock(InterviewSessionRepository.class);
    private final BatchUploadRepository batches = mock(BatchUploadRepository.class);
    private final OwnershipGuard guard = new OwnershipGuard(jobs, applications, sessions, batches);

    private JobPosting job;
    private Application selfApplication;
    private Application uploadApplication;
    private InterviewSession session;

    @BeforeEach
    void setUp() {
        User recruiterUser = withId(TestData.user("ik@test.com", UserRole.RECRUITER), RECRUITER_ID);
        User candidateUser = withId(TestData.user("aday@test.com", UserRole.CANDIDATE), CANDIDATE_ID);

        job = TestData.job(recruiterUser, "Java Geliştirici", null);
        job.setId(1L);
        selfApplication = TestData.selfApplication(job, candidateUser, TestData.hash('a'), null);
        selfApplication.setId(100L);
        uploadApplication = TestData.recruiterUpload(job, TestData.hash('b'), null);
        uploadApplication.setId(101L);
        session = new InterviewSession();
        session.setId(500L);
        session.setApplication(selfApplication);

        when(jobs.findWithRecruiterById(1L)).thenReturn(Optional.of(job));
        when(applications.findDetailById(100L)).thenReturn(Optional.of(selfApplication));
        when(applications.findDetailById(101L)).thenReturn(Optional.of(uploadApplication));
        when(sessions.findDetailById(500L)).thenReturn(Optional.of(session));
    }

    // ---------- İlan ----------

    @Test
    @DisplayName("İlan: sahibi İK erişir; başka İK, aday ve olmayan ilan 404")
    void ownedJob() {
        assertThat(guard.requireOwnedJob(1L, recruiter(RECRUITER_ID))).isSameAs(job);

        assertNotFound(() -> guard.requireOwnedJob(1L, recruiter(OTHER_RECRUITER_ID)), "İlan bulunamadı: 1");
        assertNotFound(() -> guard.requireOwnedJob(1L, candidate(RECRUITER_ID)), "İlan bulunamadı: 1");
        assertNotFound(() -> guard.requireOwnedJob(999L, recruiter(RECRUITER_ID)), "İlan bulunamadı: 999");
    }

    // ---------- Başvuru ----------

    @Test
    @DisplayName("Başvuru detayı: başvuru sahibi aday ve ilan sahibi İK erişir")
    void applicationAccessAllowed() {
        assertThat(guard.requireApplicationAccess(100L, candidate(CANDIDATE_ID))).isSameAs(selfApplication);
        assertThat(guard.requireApplicationAccess(100L, recruiter(RECRUITER_ID))).isSameAs(selfApplication);
        assertThat(guard.requireApplicationAccess(101L, recruiter(RECRUITER_ID))).isSameAs(uploadApplication);
    }

    @Test
    @DisplayName("Başvuru detayı: başka aday, başka İK ve İK yüklemesine aday erişimi 404")
    void applicationAccessDenied() {
        assertNotFound(() -> guard.requireApplicationAccess(100L, candidate(OTHER_CANDIDATE_ID)), "Başvuru bulunamadı: 100");
        assertNotFound(() -> guard.requireApplicationAccess(100L, recruiter(OTHER_RECRUITER_ID)), "Başvuru bulunamadı: 100");
        // İK yüklemesinde aday boştur; hiçbir aday sahip sayılmaz
        assertNotFound(() -> guard.requireApplicationAccess(101L, candidate(CANDIDATE_ID)), "Başvuru bulunamadı: 101");
        assertNotFound(() -> guard.requireApplicationAccess(999L, candidate(CANDIDATE_ID)), "Başvuru bulunamadı: 999");
    }

    @Test
    @DisplayName("Geri çekme / mülakat başlatma yalnızca başvuru sahibi adaya açık")
    void candidateOwnedApplication() {
        assertThat(guard.requireCandidateOwnedApplication(100L, candidate(CANDIDATE_ID))).isSameAs(selfApplication);

        assertNotFound(() -> guard.requireCandidateOwnedApplication(100L, recruiter(RECRUITER_ID)), "Başvuru bulunamadı: 100");
        // Aynı id'ye sahip ama İK rolündeki kullanıcı aday sayılmaz
        assertNotFound(() -> guard.requireCandidateOwnedApplication(100L, recruiter(CANDIDATE_ID)), "Başvuru bulunamadı: 100");
        assertNotFound(() -> guard.requireCandidateOwnedApplication(100L, candidate(OTHER_CANDIDATE_ID)), "Başvuru bulunamadı: 100");
    }

    @Test
    @DisplayName("Başvuru kararı yalnızca ilan sahibi İK'ya açık")
    void recruiterOwnedApplication() {
        assertThat(guard.requireRecruiterOwnedApplication(100L, recruiter(RECRUITER_ID))).isSameAs(selfApplication);

        assertNotFound(() -> guard.requireRecruiterOwnedApplication(100L, recruiter(OTHER_RECRUITER_ID)), "Başvuru bulunamadı: 100");
        assertNotFound(() -> guard.requireRecruiterOwnedApplication(100L, candidate(CANDIDATE_ID)), "Başvuru bulunamadı: 100");
    }

    // ---------- Mülakat ----------

    @Test
    @DisplayName("Mülakat raporu: aday her zaman; İK yalnızca paylaşıldıysa ve kendi ilanıysa görür")
    void sessionView() {
        assertThat(guard.requireSessionView(500L, candidate(CANDIDATE_ID))).isSameAs(session);
        assertNotFound(() -> guard.requireSessionView(500L, recruiter(RECRUITER_ID)), "Mülakat oturumu bulunamadı: 500");

        session.setSharedWithRecruiter(true);
        assertThat(guard.requireSessionView(500L, recruiter(RECRUITER_ID))).isSameAs(session);
        assertNotFound(() -> guard.requireSessionView(500L, recruiter(OTHER_RECRUITER_ID)), "Mülakat oturumu bulunamadı: 500");
        assertNotFound(() -> guard.requireSessionView(500L, candidate(OTHER_CANDIDATE_ID)), "Mülakat oturumu bulunamadı: 500");
    }

    @Test
    @DisplayName("Cevap gönderme / paylaşım yalnızca oturum sahibi adaya açık (paylaşılmış olsa bile İK'ya değil)")
    void candidateOwnedSession() {
        session.setSharedWithRecruiter(true);
        assertThat(guard.requireCandidateOwnedSession(500L, candidate(CANDIDATE_ID))).isSameAs(session);

        assertNotFound(() -> guard.requireCandidateOwnedSession(500L, recruiter(RECRUITER_ID)), "Mülakat oturumu bulunamadı: 500");
        assertNotFound(() -> guard.requireCandidateOwnedSession(999L, candidate(CANDIDATE_ID)), "Mülakat oturumu bulunamadı: 999");
    }

    // ---------- Batch ----------

    @Test
    @DisplayName("Batch: sahiplik sorguda kontrol edilir; aday için sorgu bile yapılmaz")
    void ownedBatch() {
        BatchUpload batch = new BatchUpload();
        when(batches.findByIdAndRecruiterId(7L, RECRUITER_ID)).thenReturn(Optional.of(batch));
        when(batches.findByIdAndRecruiterId(7L, OTHER_RECRUITER_ID)).thenReturn(Optional.empty());

        assertThat(guard.requireOwnedBatch(7L, recruiter(RECRUITER_ID))).isSameAs(batch);
        assertNotFound(() -> guard.requireOwnedBatch(7L, recruiter(OTHER_RECRUITER_ID)), "Toplu yükleme bulunamadı: 7");
        assertNotFound(() -> guard.requireOwnedBatch(7L, candidate(RECRUITER_ID)), "Toplu yükleme bulunamadı: 7");
    }

    private static void assertNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String message) {
        assertThatThrownBy(call).isInstanceOf(ResourceNotFoundException.class).hasMessage(message);
    }

    private static User withId(User user, long id) {
        user.setId(id);
        return user;
    }
}
