package com.example.aihire.mapper;

import com.example.aihire.dto.request.CreateJobRequest;
import com.example.aihire.dto.request.UpdateJobRequest;
import com.example.aihire.dto.response.ApplicationDetailResponse;
import com.example.aihire.dto.response.ApplicationResponse;
import com.example.aihire.dto.response.CandidateComparisonDto;
import com.example.aihire.dto.response.InterviewSessionResponse;
import com.example.aihire.dto.response.JobPostingResponse;
import com.example.aihire.dto.response.PageResponse;
import com.example.aihire.dto.response.RoadmapWeekDto;
import com.example.aihire.dto.response.TurnFeedbackDto;
import com.example.aihire.dto.response.UserResponse;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.InterviewSession;
import com.example.aihire.entity.InterviewTurn;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.entity.json.RoadmapWeek;
import com.example.aihire.entity.json.TurnFeedback;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.enums.UserRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Mapper sınıflarının birim testleri (veritabanı gerektirmez).
 */
class MapperTest {

    private final UserMapper userMapper = new UserMapper();
    private final JobPostingMapper jobMapper = new JobPostingMapper();
    private final ApplicationMapper applicationMapper = new ApplicationMapper();
    private final InterviewMapper interviewMapper = new InterviewMapper();

    // =====================================================================
    // UserMapper
    // =====================================================================

    @Test
    @DisplayName("UserResponse şifre ve CV metnini dışarı vermez, CV varlığını bayrakla gösterir")
    void userResponseHidesSensitiveFields() {
        User user = user(1L, UserRole.CANDIDATE);
        user.setProfileCvText("CV metni");
        user.setTalentPoolConsent(true);

        UserResponse response = userMapper.toResponse(user);

        assertThat(response.hasProfileCv()).isTrue();
        assertThat(response.talentPoolConsent()).isTrue();
        assertThat(response.toString()).doesNotContain("hash").doesNotContain("CV metni");
    }

    // =====================================================================
    // JobPostingMapper
    // =====================================================================

    @Test
    @DisplayName("Yetkinlikler temizlenir: boşluklar silinir, büyük/küçük harf farkıyla tekrar edenler çıkarılır")
    void normalizesSkills() {
        List<String> result = JobPostingMapper.normalizeSkills(List.of(" Java ", "java", "Docker", "JAVA", "İzmir"));

        assertThat(result).containsExactly("Java", "Docker", "İzmir");
    }

    @Test
    @DisplayName("İlan isteği entity'ye kırpılarak aktarılır; güncelleme tüm alanları değiştirir")
    void createAndUpdateJob() {
        User recruiter = user(5L, UserRole.RECRUITER);
        JobPosting job = jobMapper.toEntity(
                new CreateJobRequest("  Backend  ", " Örnek ", " Açıklama ", List.of("Java", "java"), 2), recruiter);

        assertThat(job.getTitle()).isEqualTo("Backend");
        assertThat(job.getCompanyName()).isEqualTo("Örnek");
        assertThat(job.getRequiredSkills()).containsExactly("Java");
        assertThat(job.getRecruiter()).isSameAs(recruiter);
        assertThat(job.isActive()).isTrue();

        jobMapper.updateEntity(job, new UpdateJobRequest("Frontend", "Yeni", "Yeni açıklama", List.of("React"), 4));
        JobPostingResponse response = jobMapper.toResponse(job);

        assertThat(response.title()).isEqualTo("Frontend");
        assertThat(response.requiredSkills()).containsExactly("React");
        assertThat(response.minExperienceYears()).isEqualTo(4);
        assertThat(response.recruiterId()).isEqualTo(5L);
    }

    // =====================================================================
    // ApplicationMapper
    // =====================================================================

    @Test
    @DisplayName("Analiz bitmemiş başvuruda listeler boş döner (null değil); İK yüklemesinde candidateId null")
    void unanalyzedRecruiterUpload() {
        Application app = application(ApplicationSource.RECRUITER_UPLOAD, null);

        ApplicationDetailResponse detail = applicationMapper.toDetail(app);
        ApplicationResponse summary = applicationMapper.toResponse(app);

        assertThat(detail.candidateId()).isNull();
        assertThat(detail.aiStrengths()).isEmpty();
        assertThat(detail.careerRoadmap()).isEmpty();
        assertThat(detail.projectVerificationQuestions()).isEmpty();
        assertThat(summary.jobTitle()).isEqualTo("Backend");
        assertThat(summary.candidateId()).isNull();
    }

    @Test
    @DisplayName("Analiz sonuçları ve yol haritası eksiksiz aktarılır")
    void analyzedSelfApplication() {
        Application app = application(ApplicationSource.SELF_APPLIED, user(9L, UserRole.CANDIDATE));
        app.setAiMatchScore(82);
        app.setAiMatchedSkills(List.of("Java"));
        app.setAiMissingSkills(List.of("Docker"));
        app.setCareerRoadmap(List.of(new RoadmapWeek(1, "Docker", "Dockerfile yaz", "Çalışan imaj")));

        ApplicationDetailResponse detail = applicationMapper.toDetail(app);
        CandidateComparisonDto comparison = applicationMapper.toComparison(app);

        assertThat(detail.candidateId()).isEqualTo(9L);
        assertThat(detail.aiMatchScore()).isEqualTo(82);
        assertThat(detail.careerRoadmap()).containsExactly(new RoadmapWeekDto(1, "Docker", "Dockerfile yaz", "Çalışan imaj"));
        assertThat(comparison.matchedSkills()).containsExactly("Java");
        assertThat(comparison.missingSkills()).containsExactly("Docker");
    }

    @Test
    @DisplayName("Yol haritası DTO <-> entity dönüşümü kayıpsızdır")
    void roadmapRoundTrip() {
        List<RoadmapWeekDto> dtos = List.of(new RoadmapWeekDto(1, "a", "b", "c"), new RoadmapWeekDto(2, "d", "e", "f"));

        assertThat(applicationMapper.toRoadmapDtos(applicationMapper.toRoadmapEntities(dtos))).isEqualTo(dtos);
        assertThat(applicationMapper.toRoadmapEntities(null)).isEmpty();
    }

    // =====================================================================
    // InterviewMapper
    // =====================================================================

    @Test
    @DisplayName("Oturum turlarıyla birlikte aktarılır; cevaplanmamış turun geri bildirimi null'dır")
    void sessionWithTurns() {
        Application app = application(ApplicationSource.SELF_APPLIED, user(9L, UserRole.CANDIDATE));
        app.setId(77L);
        InterviewSession session = new InterviewSession();
        session.setApplication(app);

        InterviewTurn answered = turn(1);
        answered.setCandidateAnswer("Cevap");
        answered.setAiScore(85);
        answered.setAiFeedback(new TurnFeedback(List.of("iyi"), null, "ideal"));
        session.addTurn(answered);
        session.addTurn(turn(2));

        InterviewSessionResponse response = interviewMapper.toSessionResponse(session);

        assertThat(response.applicationId()).isEqualTo(77L);
        assertThat(response.turns()).hasSize(2);
        assertThat(response.turns().get(0).feedback())
                .isEqualTo(new TurnFeedbackDto(List.of("iyi"), List.of(), "ideal")); // null liste -> boş liste
        assertThat(response.turns().get(1).feedback()).isNull();
        assertThat(response.currentDifficulty()).isEqualTo(DifficultyLevel.MEDIUM);
    }

    // =====================================================================
    // PageResponse
    // =====================================================================

    @Test
    @DisplayName("PageResponse sayfa bilgilerini doğru aktarır ve içeriği dönüştürür")
    void pageResponse() {
        var page = new PageImpl<>(List.of(1, 2), PageRequest.of(1, 2), 5);

        PageResponse<String> response = PageResponse.from(page, i -> "öğe-" + i);

        assertThat(response.content()).containsExactly("öğe-1", "öğe-2");
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(5);
        assertThat(response.totalPages()).isEqualTo(3);
        assertThat(response.last()).isFalse();
    }

    // =====================================================================
    // Yardımcılar
    // =====================================================================

    private static User user(Long id, UserRole role) {
        User user = new User();
        user.setId(id);
        user.setFullName("Test Kullanıcı");
        user.setEmail("test@ornek.com");
        user.setPassword("$2a$10$hash");
        user.setRole(role);
        return user;
    }

    private static Application application(ApplicationSource source, User candidate) {
        JobPosting job = new JobPosting();
        job.setId(3L);
        job.setTitle("Backend");
        job.setCompanyName("Örnek");
        Application app = new Application();
        app.setJob(job);
        app.setSource(source);
        app.setCandidate(candidate);
        app.setCandidateFullName("Aday");
        return app;
    }

    private static InterviewTurn turn(int number) {
        InterviewTurn turn = new InterviewTurn();
        turn.setTurnNumber(number);
        turn.setDifficulty(DifficultyLevel.MEDIUM);
        turn.setQuestionText("Soru " + number);
        return turn;
    }
}
