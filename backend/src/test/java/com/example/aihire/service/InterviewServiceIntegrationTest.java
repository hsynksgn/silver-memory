package com.example.aihire.service;

import com.example.aihire.dto.request.SubmitAnswerRequest;
import com.example.aihire.dto.response.InterviewEvaluationResult;
import com.example.aihire.dto.response.InterviewQuestionResult;
import com.example.aihire.dto.response.InterviewSessionResponse;
import com.example.aihire.dto.response.InterviewTurnResponse;
import com.example.aihire.dto.response.SubmitAnswerResponse;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.enums.InterviewStatus;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.BusinessRuleException;
import com.example.aihire.exception.DuplicateResourceException;
import com.example.aihire.exception.InvalidStateTransitionException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.function.IntConsumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;

/**
 * Adaptif mülakat uçtan uca (gerçek veritabanı; AI değerlendirmesi puanları belirlemek için stub'lanır):
 * zorluk geçişleri, ağırlıklı genel skor, ön koşullar, çift gönderim, süre dolumu, paylaşım ve görünürlük.
 */
class InterviewServiceIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private InterviewService service;
    @Autowired
    private ApplicationService applicationService;

    private User recruiter;
    private User candidate;
    private Long applicationId;

    @BeforeEach
    void setUp() {
        recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        candidate = saveUser("aday@example.com", UserRole.CANDIDATE, false);
        JobPosting job = saveJob(recruiter, "Java Developer", List.of("Java", "Spring Boot", "PostgreSQL"));
        applicationId = applicationService.apply(principal(candidate), job.getId(), cvFile("cv.pdf", "1")).id();
        awaitAnalysisIdle();
    }

    @Test
    @DisplayName("5 tur: zorluk puana göre kademeli değişir, genel skor zorluk ağırlıklıdır, oturum COMPLETED olur")
    void fullSession() {
        stubScores(90, 90, 40, 60, 100);
        InterviewSessionResponse session = service.start(applicationId, principal(candidate));

        assertThat(session.status()).isEqualTo(InterviewStatus.IN_PROGRESS);
        assertThat(session.currentTurn()).isEqualTo(1);
        assertThat(session.expiresAt()).isAfter(session.startedAt());
        assertThat(session.turns()).singleElement().satisfies(turn -> {
            assertThat(turn.difficulty()).isEqualTo(DifficultyLevel.MEDIUM);
            assertThat(turn.questionText()).isNotBlank();
            assertThat(turn.candidateAnswer()).isNull();
        });

        // 90 → yukarı, 90 → HARD'da kalır, 40 → aşağı, 60 → aynı
        List<DifficultyLevel> expectedNext = List.of(DifficultyLevel.HARD, DifficultyLevel.HARD,
                DifficultyLevel.MEDIUM, DifficultyLevel.MEDIUM);
        for (int turn = 1; turn <= 4; turn++) {
            SubmitAnswerResponse response = service.submitAnswer(session.id(), principal(candidate), answer(turn));
            assertThat(response.sessionStatus()).isEqualTo(InterviewStatus.IN_PROGRESS);
            assertThat(response.nextDifficulty()).isEqualTo(expectedNext.get(turn - 1));
            assertThat(response.nextTurn().turnNumber()).isEqualTo(turn + 1);
            assertThat(response.nextTurn().difficulty()).isEqualTo(expectedNext.get(turn - 1));
            assertThat(response.evaluatedTurn().feedback().idealApproach()).isNotBlank();
            assertThat(response.overallScore()).isNull();
        }

        SubmitAnswerResponse last = service.submitAnswer(session.id(), principal(candidate), answer(5));
        assertThat(last.sessionStatus()).isEqualTo(InterviewStatus.COMPLETED);
        assertThat(last.nextTurn()).isNull();
        // (90×1.0 + 90×1.2 + 40×1.2 + 60×1.0 + 100×1.0) / 5 = 81.2
        assertThat(last.overallScore()).isEqualTo(81);

        InterviewSessionResponse report = service.getSession(session.id(), principal(candidate));
        assertThat(report.status()).isEqualTo(InterviewStatus.COMPLETED);
        assertThat(report.summaryFeedback()).isNotBlank();
        assertThat(report.completedAt()).isNotNull();
        assertThat(report.turns()).hasSize(5).allSatisfy(turn -> {
            assertThat(turn.candidateAnswer()).startsWith("Cevap");
            assertThat(turn.answeredAt()).isNotNull();
            assertThat(turn.timeSpentSeconds()).isEqualTo(30);
        });
        assertThat(report.turns()).extracting(InterviewTurnResponse::aiScore).containsExactly(90, 90, 40, 60, 100);
        assertThatThrownBy(() -> service.submitAnswer(session.id(), principal(candidate), answer(5)))
                .isInstanceOf(InvalidStateTransitionException.class);
    }

    @Test
    @DisplayName("Ön koşullar: sahiplik (404), başvuru durumu (422), aktif oturum (409) ve en fazla 3 oturum (422)")
    void startRules() {
        User other = saveUser("diger@example.com", UserRole.CANDIDATE, false);
        assertThatThrownBy(() -> service.start(applicationId, principal(other))).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.start(applicationId, principal(recruiter))).isInstanceOf(ResourceNotFoundException.class);

        jdbcTemplate.update("UPDATE applications SET status = 'FAILED' WHERE id = ?", applicationId);
        assertThatThrownBy(() -> service.start(applicationId, principal(candidate))).isInstanceOf(BusinessRuleException.class);
        jdbcTemplate.update("UPDATE applications SET status = ? WHERE id = ?", ApplicationStatus.REJECTED.name(), applicationId);

        Long first = service.start(applicationId, principal(candidate)).id();
        assertThatThrownBy(() -> service.start(applicationId, principal(candidate))).isInstanceOf(DuplicateResourceException.class);

        // Süresi dolan oturum yenisinin açılmasına engel olmaz, ama toplam hakka sayılır
        expire(first);
        Long second = service.start(applicationId, principal(candidate)).id();
        expire(second);
        service.start(applicationId, principal(candidate));
        jdbcTemplate.update("UPDATE interview_sessions SET status = 'COMPLETED' WHERE application_id = ? AND status = 'IN_PROGRESS'",
                applicationId);
        assertThatThrownBy(() -> service.start(applicationId, principal(candidate)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("3");
        assertThat(service.getSession(first, principal(candidate)).status()).isEqualTo(InterviewStatus.EXPIRED);
    }

    @Test
    @DisplayName("Cevap kuralları: yanlış tur numarası ve aynı turun ikinci kez gönderilmesi 409; başkasının oturumu 404")
    void answerRules() {
        stubScores(60, 60, 60, 60, 60);
        Long sessionId = service.start(applicationId, principal(candidate)).id();

        assertThatThrownBy(() -> service.submitAnswer(sessionId, principal(candidate), answer(2)))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("Beklenen tur: 1");
        service.submitAnswer(sessionId, principal(candidate), answer(1));
        assertThatThrownBy(() -> service.submitAnswer(sessionId, principal(candidate), answer(1)))
                .isInstanceOf(DuplicateResourceException.class);
        User other = saveUser("diger@example.com", UserRole.CANDIDATE, false);
        assertThatThrownBy(() -> service.submitAnswer(sessionId, principal(other), answer(2)))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThat(service.getSession(sessionId, principal(candidate)).turns()).hasSize(2);
    }

    @Test
    @DisplayName("AI değerlendirmesi sürerken aynı tur başka istekle işlenirse ikinci yazım 409 olur, tur bir kez kaydedilir")
    void concurrentAnswerIsRejected() {
        Long sessionId = service.start(applicationId, principal(candidate)).id();
        // Değerlendirme sırasında başka bir isteğin oturumu değiştirdiğini taklit et (sürüm artar)
        stubScores(turn -> jdbcTemplate.update("UPDATE interview_sessions SET version = version + 1 WHERE id = ?", sessionId),
                70, 70, 70, 70, 70);

        assertThatThrownBy(() -> service.submitAnswer(sessionId, principal(candidate), answer(1)))
                .isInstanceOf(DuplicateResourceException.class);

        InterviewSessionResponse session = service.getSession(sessionId, principal(candidate));
        assertThat(session.currentTurn()).isEqualTo(1);
        assertThat(session.turns()).singleElement().satisfies(turn -> assertThat(turn.candidateAnswer()).isNull());
    }

    @Test
    @DisplayName("AI değerlendirmesi sürerken oturumun süresi dolarsa aday 'süresi doldu' mesajını alır, cevap kaydedilmez")
    void expiredDuringEvaluation() {
        Long sessionId = service.start(applicationId, principal(candidate)).id();
        // Zamanlanmış işin değerlendirme sırasında oturumu kapattığını taklit et (durum + sürüm değişir)
        stubScores(turn -> jdbcTemplate.update(
                "UPDATE interview_sessions SET status = 'EXPIRED', version = version + 1 WHERE id = ?", sessionId),
                70, 70, 70, 70, 70);

        assertThatThrownBy(() -> service.submitAnswer(sessionId, principal(candidate), answer(1)))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("süresi doldu");
        assertThat(service.getSession(sessionId, principal(candidate)).turns())
                .singleElement().satisfies(turn -> assertThat(turn.candidateAnswer()).isNull());
    }

    @Test
    @DisplayName("Süre dolunca cevap reddedilir ve oturum EXPIRED kaydedilir; zamanlanmış iş de süresi dolanları kapatır")
    void expiry() {
        Long sessionId = service.start(applicationId, principal(candidate)).id();
        jdbcTemplate.update("UPDATE interview_sessions SET expires_at = now() - interval '1 minute' WHERE id = ?", sessionId);

        assertThatThrownBy(() -> service.submitAnswer(sessionId, principal(candidate), answer(1)))
                .isInstanceOf(InvalidStateTransitionException.class)
                .hasMessageContaining("süresi doldu");
        assertThat(sessionStatus(sessionId)).isEqualTo("EXPIRED");

        Long second = service.start(applicationId, principal(candidate)).id();
        jdbcTemplate.update("UPDATE interview_sessions SET expires_at = now() - interval '1 minute' WHERE id = ?", second);
        service.expireSessionsJob();
        assertThat(sessionStatus(second)).isEqualTo("EXPIRED");
    }

    @Test
    @DisplayName("Paylaşım: yalnızca tamamlanmış rapor paylaşılır; İK yalnızca paylaşılmış oturumu görür, geri alınınca 404")
    void sharingAndVisibility() {
        stubScores(70, 70, 70, 70, 70);
        Long sessionId = service.start(applicationId, principal(candidate)).id();

        assertThatThrownBy(() -> service.share(sessionId, principal(candidate), true)).isInstanceOf(BusinessRuleException.class);
        for (int turn = 1; turn <= 5; turn++) {
            service.submitAnswer(sessionId, principal(candidate), answer(turn));
        }
        assertThatThrownBy(() -> service.getSession(sessionId, principal(recruiter))).isInstanceOf(ResourceNotFoundException.class);
        assertThat(service.listForApplication(applicationId, principal(recruiter))).isEmpty();
        assertThatThrownBy(() -> service.share(sessionId, principal(recruiter), true)).isInstanceOf(ResourceNotFoundException.class);

        assertThat(service.share(sessionId, principal(candidate), true).sharedWithRecruiter()).isTrue();
        assertThat(service.getSession(sessionId, principal(recruiter)).overallScore()).isEqualTo(70);
        assertThat(service.listForApplication(applicationId, principal(recruiter))).hasSize(1);
        User otherRecruiter = saveUser("baska@example.com", UserRole.RECRUITER, false);
        assertThatThrownBy(() -> service.getSession(sessionId, principal(otherRecruiter))).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.listForApplication(applicationId, principal(otherRecruiter)))
                .isInstanceOf(ResourceNotFoundException.class);

        service.share(sessionId, principal(candidate), false);
        assertThatThrownBy(() -> service.getSession(sessionId, principal(recruiter))).isInstanceOf(ResourceNotFoundException.class);
        assertThat(service.listForApplication(applicationId, principal(candidate))).hasSize(1);
    }

    private static SubmitAnswerRequest answer(int turn) {
        return new SubmitAnswerRequest(turn, "Cevap " + turn + ": önbellek ve indeks kullanırdım.", 30);
    }

    private void stubScores(int... scores) {
        stubScores(turn -> { }, scores);
    }

    /** Değerlendirmeyi tur numarasına göre sabit puanla stub'lar; {@code duringCall} AI çağrısı sırasında çalışır. */
    private void stubScores(IntConsumer duringCall, int... scores) {
        doAnswer(invocation -> {
            int turn = invocation.getArgument(2);
            int total = invocation.getArgument(3);
            duringCall.accept(turn);
            boolean last = turn >= total;
            return new InterviewEvaluationResult(scores[turn - 1], List.of("Doğru nokta"), List.of("Eksik kavram"),
                    "İdeal yaklaşım", last ? null : new InterviewQuestionResult("Soru " + (turn + 1) + "?", "Proje " + (turn + 1)),
                    last ? "Genel değerlendirme" : null);
        }).when(geminiService).evaluateAnswer(any(), any(), anyInt(), anyInt(), any(), any(), any(), any());
    }

    private void expire(Long sessionId) {
        jdbcTemplate.update("UPDATE interview_sessions SET status = 'EXPIRED' WHERE id = ?", sessionId);
    }

    private String sessionStatus(Long sessionId) {
        return jdbcTemplate.queryForObject("SELECT status FROM interview_sessions WHERE id = ?", String.class, sessionId);
    }
}
