package com.example.aihire.repository;

import com.example.aihire.entity.Application;
import com.example.aihire.entity.InterviewSession;
import com.example.aihire.entity.InterviewTurn;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.entity.json.TurnFeedback;
import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.enums.InterviewStatus;
import com.example.aihire.enums.UserRole;
import com.example.aihire.support.AbstractRepositoryTest;
import com.example.aihire.support.TestData;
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

/**
 * InterviewSessionRepository ve InterviewTurnRepository testleri.
 */
class InterviewSessionRepositoryTest extends AbstractRepositoryTest {

    @Autowired
    private InterviewSessionRepository sessionRepository;

    @Autowired
    private InterviewTurnRepository turnRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private JobPostingRepository jobRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager entityManager;

    private Application application;

    @BeforeEach
    void setUp() {
        User recruiter = userRepository.save(TestData.user("ik@ornek.com", UserRole.RECRUITER));
        User candidate = userRepository.save(TestData.user("aday@ornek.com", UserRole.CANDIDATE));
        JobPosting job = jobRepository.save(TestData.job(recruiter, "Backend", TestData.axis(0)));
        application = applicationRepository.save(TestData.selfApplication(job, candidate, TestData.hash('a'), null));
    }

    @Test
    @DisplayName("Turlar oturumla birlikte kaydedilir (cascade) ve tur numarasına göre sıralı gelir")
    void savesTurnsWithSessionInOrder() {
        InterviewSession session = newSession();
        // Turları bilerek ters sırada ekliyoruz; @OrderBy sıralamayı düzeltmeli
        session.addTurn(turn(2, DifficultyLevel.HARD));
        session.addTurn(turn(1, DifficultyLevel.MEDIUM));
        Long id = sessionRepository.saveAndFlush(session).getId();
        entityManager.clear();

        InterviewSession found = sessionRepository.findDetailById(id).orElseThrow();

        assertThat(found.getTurns()).extracting(InterviewTurn::getTurnNumber).containsExactly(1, 2);
        assertThat(found.getCurrentDifficulty()).isEqualTo(DifficultyLevel.MEDIUM);
        assertThat(found.getStatus()).isEqualTo(InterviewStatus.IN_PROGRESS);
        assertThat(found.isSharedWithRecruiter()).isFalse(); // varsayılan: paylaşılmaz
        // Sahiplik kontrolleri için gereken ilişkiler yüklenmiş olmalı
        assertThat(Hibernate.isInitialized(found.getApplication().getJob().getRecruiter())).isTrue();
        assertThat(Hibernate.isInitialized(found.getApplication().getCandidate())).isTrue();
    }

    @Test
    @DisplayName("Geri bildirim jsonb nesnesi olarak yazılıp aynen okunur")
    void persistsFeedbackAsJsonb() {
        InterviewSession session = newSession();
        InterviewTurn turn = turn(1, DifficultyLevel.MEDIUM);
        turn.setCandidateAnswer("Cevabım");
        turn.setAiScore(72);
        turn.setAiFeedback(new TurnFeedback(List.of("Doğru nokta"), List.of("Eksik kavram"), "İdeal yaklaşım"));
        session.addTurn(turn);
        Long sessionId = sessionRepository.saveAndFlush(session).getId();
        entityManager.clear();

        InterviewTurn found = turnRepository.findBySessionIdAndTurnNumber(sessionId, 1).orElseThrow();

        assertThat(found.isAnswered()).isTrue();
        assertThat(found.getAiFeedback())
                .isEqualTo(new TurnFeedback(List.of("Doğru nokta"), List.of("Eksik kavram"), "İdeal yaklaşım"));
    }

    @Test
    @DisplayName("Bir başvuru için aynı anda iki aktif oturum olamaz (uk_active_session)")
    void onlyOneActiveSessionPerApplication() {
        sessionRepository.saveAndFlush(newSession());

        assertThat(sessionRepository.existsByApplicationIdAndStatus(application.getId(), InterviewStatus.IN_PROGRESS))
                .isTrue();
        assertThatThrownBy(() -> sessionRepository.saveAndFlush(newSession()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Tamamlanmış oturum varken yeni aktif oturum açılabilir; toplam sayı doğru sayılır")
    void completedSessionsDoNotBlockNewOnes() {
        InterviewSession completed = newSession();
        completed.setStatus(InterviewStatus.COMPLETED);
        sessionRepository.saveAndFlush(completed);
        sessionRepository.saveAndFlush(newSession());

        assertThat(sessionRepository.countByApplicationId(application.getId())).isEqualTo(2);
        assertThat(sessionRepository.findByApplicationIdOrderByStartedAtDesc(application.getId())).hasSize(2);
    }

    @Test
    @DisplayName("Aynı oturumda aynı tur numarası iki kez olamaz (uk_session_turn)")
    void turnNumberIsUniquePerSession() {
        InterviewSession session = newSession();
        session.addTurn(turn(1, DifficultyLevel.MEDIUM));
        session.addTurn(turn(1, DifficultyLevel.EASY));

        assertThatThrownBy(() -> sessionRepository.saveAndFlush(session))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private InterviewSession newSession() {
        InterviewSession session = new InterviewSession();
        session.setApplication(application);
        return session;
    }

    private InterviewTurn turn(int number, DifficultyLevel difficulty) {
        InterviewTurn turn = new InterviewTurn();
        turn.setTurnNumber(number);
        turn.setDifficulty(difficulty);
        turn.setQuestionText("Soru " + number);
        turn.setReferencedCvProject("E-ticaret projesi");
        return turn;
    }
}
