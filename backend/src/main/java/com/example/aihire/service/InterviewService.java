package com.example.aihire.service;

import com.example.aihire.config.AppProperties;
import com.example.aihire.dto.request.SubmitAnswerRequest;
import com.example.aihire.dto.response.InterviewEvaluationResult;
import com.example.aihire.dto.response.InterviewQuestionResult;
import com.example.aihire.dto.response.InterviewSessionResponse;
import com.example.aihire.dto.response.SubmitAnswerResponse;
import com.example.aihire.dto.response.TurnFeedbackDto;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.InterviewSession;
import com.example.aihire.entity.InterviewTurn;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.enums.InterviewStatus;
import com.example.aihire.exception.BusinessRuleException;
import com.example.aihire.exception.DuplicateResourceException;
import com.example.aihire.exception.InvalidStateTransitionException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.mapper.InterviewMapper;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.InterviewSessionRepository;
import com.example.aihire.security.OwnershipGuard;
import com.example.aihire.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Adaptif mülakat simülasyonu (Senaryo 2.3, Bölüm 6.6).
 * <p>
 * Yapay zekâya yalnızca maskelenmiş CV gider (Bölüm 6.4); adayın cevabı maskelenmez, çünkü maskeleme kuralları
 * teknik cevaplardaki sayı ve tarihleri bozabilir ve cevap zaten aday tarafından bu amaçla yazılır.
 * <p>
 * Her yapay zekâ çağrısı (soru üretme, cevap değerlendirme) transaction DIŞINDA yapılır; birkaç saniye süren
 * dış çağrı boyunca veritabanı bağlantısı ve satır kilidi tutulmaz. Akış her işlemde aynıdır:
 * (1) kısa okuma transaction'ı: sahiplik + kurallar + AI'a gidecek verinin kopyası →
 * (2) AI çağrısı → (3) kısa yazma transaction'ı: durum yeniden kontrol edilir, sonuç yazılır.
 * <p>
 * Çift gönderim ve eşzamanlılık: okuma anındaki oturum sürümü yazma anında yeniden karşılaştırılır; arada
 * başka bir cevap işlendiyse (veya oturum süresi dolduysa) istek 409 ile reddedilir. Aynı başvuruda iki
 * oturumun aynı anda açılmasını ise veritabanındaki kısmi unique index ({@code uk_active_session}) engeller.
 */
@Service
public class InterviewService {

    private static final Logger log = LoggerFactory.getLogger(InterviewService.class);

    /** Mülakat başlatılabilen başvuru durumları (Bölüm 6.6 ön koşulları). */
    static final Set<ApplicationStatus> INTERVIEWABLE =
            EnumSet.of(ApplicationStatus.ANALYZED, ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED);

    /** Zorluk geçiş eşikleri (Bölüm 6.6). */
    static final int HARDER_THRESHOLD = 80;
    static final int EASIER_THRESHOLD = 50;

    private static final int PROJECT_MAX_LENGTH = 200;

    private final InterviewSessionRepository sessionRepository;
    private final ApplicationRepository applicationRepository;
    private final OwnershipGuard ownershipGuard;
    private final GeminiService geminiService;
    private final PiiMaskingService piiMaskingService;
    private final InterviewMapper mapper;
    private final AppProperties.Interview settings;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public InterviewService(InterviewSessionRepository sessionRepository, ApplicationRepository applicationRepository,
                            OwnershipGuard ownershipGuard, GeminiService geminiService,
                            PiiMaskingService piiMaskingService, InterviewMapper mapper, AppProperties properties,
                            PlatformTransactionManager transactionManager, Clock clock) {
        this.sessionRepository = sessionRepository;
        this.applicationRepository = applicationRepository;
        this.ownershipGuard = ownershipGuard;
        this.geminiService = geminiService;
        this.piiMaskingService = piiMaskingService;
        this.mapper = mapper;
        this.settings = properties.interview();
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    // =====================================================================
    // Oturum başlatma
    // =====================================================================

    /**
     * Başvuru için yeni mülakat oturumu açar ve ilk soruyu (MEDIUM) üretir.
     *
     * @throws ResourceNotFoundException     başvuru yoksa veya adaya ait değilse
     * @throws BusinessRuleException         başvuru durumu uygun değilse veya oturum hakkı dolduysa (422)
     * @throws DuplicateResourceException    başvurunun devam eden bir oturumu varsa (409)
     */
    public InterviewSessionResponse start(Long applicationId, UserPrincipal principal) {
        // (1) Kurallar ve AI'a gidecek verinin kopyası. Süresi dolmuş aktif oturum varsa önce kapatılır ki
        // aday yeni oturum açabilsin; bu yüzden okuma transaction'ı yazabilir.
        StartInput input = transactionTemplate.execute(status -> {
            Application app = ownershipGuard.requireCandidateOwnedApplication(applicationId, principal);
            expireDueSessions();
            checkCanStart(app);
            return new StartInput(app.getCvRawText(), JobContext.from(app.getJob()));
        });

        // (2) İlk soru: CV'deki bir proje + ilandaki kritik bir teknoloji
        DifficultyLevel difficulty = DifficultyLevel.MEDIUM;
        InterviewQuestionResult question = geminiService.firstQuestion(
                piiMaskingService.mask(input.cvText()), input.job(), difficulty);

        // (3) Oturumu kaydet; AI çağrısı sürerken aynı istek tekrar geldiyse kurallar yeniden kontrol edilir
        try {
            return transactionTemplate.execute(status -> {
                Application app = ownershipGuard.requireCandidateOwnedApplication(applicationId, principal);
                checkCanStart(app);
                InterviewSession session = new InterviewSession();
                session.setApplication(app);
                session.setCurrentDifficulty(difficulty);
                session.setCurrentTurn(1);
                session.setExpiresAt(clock.instant().plus(settings.sessionTtl()));
                session.addTurn(newTurn(1, difficulty, question));
                sessionRepository.saveAndFlush(session); // unique index çakışması burada yakalansın
                return mapper.toSessionResponse(session);
            });
        } catch (DataIntegrityViolationException e) {
            // Aynı anda iki başlatma isteği: biri kazandı, diğerinin AI sorusu kullanılmaz
            throw new DuplicateResourceException("Bu başvuru için devam eden bir mülakat oturumu zaten var.");
        }
    }

    private void checkCanStart(Application app) {
        if (!INTERVIEWABLE.contains(app.getStatus())) {
            throw new BusinessRuleException(
                    "Mülakat simülasyonu yalnızca analizi tamamlanmış başvurular için başlatılabilir.");
        }
        if (sessionRepository.existsByApplicationIdAndStatus(app.getId(), InterviewStatus.IN_PROGRESS)) {
            throw new DuplicateResourceException("Bu başvuru için devam eden bir mülakat oturumu zaten var.");
        }
        if (sessionRepository.countByApplicationId(app.getId()) >= settings.maxSessionsPerApplication()) {
            throw new BusinessRuleException("Bu başvuru için en fazla " + settings.maxSessionsPerApplication()
                    + " mülakat oturumu açılabilir.");
        }
    }

    // =====================================================================
    // Cevap gönderme
    // =====================================================================

    /**
     * Mevcut turun cevabını puanlar, zorluğu ayarlar ve sıradaki soruyu ekler; 5. turda oturumu tamamlar.
     *
     * @throws InvalidStateTransitionException oturum devam etmiyorsa (tamamlandı / süresi doldu) (409)
     * @throws DuplicateResourceException      tur numarası mevcut turla eşleşmiyorsa veya tur zaten
     *                                         cevaplandıysa (çift gönderim) (409)
     */
    public SubmitAnswerResponse submitAnswer(Long sessionId, UserPrincipal principal, SubmitAnswerRequest request) {
        // (1) Okuma: sahiplik, durum, tur eşleşmesi ve AI'a gidecek verinin kopyası
        AnswerInput input = transactionTemplate.execute(status -> {
            InterviewSession session = ownershipGuard.requireCandidateOwnedSession(sessionId, principal);
            if (expireIfDue(session)) {
                return null; // süresi doldu: EXPIRED commit edilsin, hata transaction dışında fırlatılır
            }
            requireAnswerable(session, request.turnNumber());
            InterviewTurn turn = currentTurn(session);
            List<PreviousTurn> previous = session.getTurns().stream()
                    .filter(t -> t.getTurnNumber() < turn.getTurnNumber())
                    .map(t -> new PreviousTurn(t.getTurnNumber(), t.getReferencedCvProject(), t.getQuestionText()))
                    .toList();
            Application app = session.getApplication();
            return new AnswerInput(session.getVersion(), app.getCvRawText(), JobContext.from(app.getJob()),
                    turn.getTurnNumber(), turn.getDifficulty(), turn.getQuestionText(), previous);
        });
        if (input == null) {
            throw expiredException();
        }

        // (2) Değerlendirme + (son tur değilse) sonraki soru
        InterviewEvaluationResult evaluation = geminiService.evaluateAnswer(
                piiMaskingService.mask(input.cvText()), input.job(), input.turnNumber(), InterviewSession.TOTAL_TURNS,
                input.difficulty(), input.question(), request.answer(), input.previousTurns());

        // (3) Yazma: arada başka bir cevap işlendiyse sürüm değişmiştir → 409
        try {
            return transactionTemplate.execute(status -> {
                InterviewSession session = ownershipGuard.requireCandidateOwnedSession(sessionId, principal);
                // Önce durum: AI çağrısı sürerken oturumun süresi dolduysa aday doğru mesajı ("süresi doldu") almalı;
                // sürüm farkı (başka bir isteğin cevabı) ancak oturum hâlâ devam ediyorsa anlamlıdır.
                requireAnswerable(session, request.turnNumber());
                if (session.getVersion() != input.version()) {
                    throw new DuplicateResourceException(
                            "Bu tur başka bir istekle zaten cevaplandı veya oturum değişti. Sayfayı yenileyin.");
                }
                return applyEvaluation(session, request, evaluation);
            });
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new DuplicateResourceException(
                    "Bu tur başka bir istekle zaten cevaplandı veya oturum değişti. Sayfayı yenileyin.");
        }
    }

    private SubmitAnswerResponse applyEvaluation(InterviewSession session, SubmitAnswerRequest request,
                                                 InterviewEvaluationResult evaluation) {
        Instant now = clock.instant();
        InterviewTurn turn = currentTurn(session);
        turn.setCandidateAnswer(request.answer());
        turn.setAiScore(evaluation.score());
        turn.setAiFeedback(mapper.toFeedbackEntity(new TurnFeedbackDto(
                nullSafe(evaluation.correctPoints()), nullSafe(evaluation.missedConcepts()),
                evaluation.idealApproach())));
        turn.setAnsweredAt(now);
        turn.setTimeSpentSeconds(request.timeSpentSeconds());

        DifficultyLevel next = nextDifficulty(turn.getDifficulty(), evaluation.score());
        InterviewTurn nextTurn = null;
        if (turn.getTurnNumber() < InterviewSession.TOTAL_TURNS) {
            nextTurn = newTurn(turn.getTurnNumber() + 1, next, evaluation.nextQuestion());
            session.addTurn(nextTurn);
            session.setCurrentTurn(nextTurn.getTurnNumber());
            session.setCurrentDifficulty(next);
        } else {
            // Son tur: genel skor ve oturum sonu değerlendirme; oturum tamamlanır
            session.setOverallScore(overallScore(session.getTurns()));
            session.setSummaryFeedback(evaluation.sessionSummary());
            session.setStatus(InterviewStatus.COMPLETED);
            session.setCompletedAt(now);
        }
        sessionRepository.flush(); // optimistic lock çakışması transaction içinde ortaya çıksın; yeni turun zamanı dolsun
        return new SubmitAnswerResponse(
                mapper.toTurnResponse(turn),
                nextTurn == null ? null : mapper.toTurnResponse(nextTurn),
                session.getStatus(),
                nextTurn == null ? null : next,
                session.getOverallScore());
    }

    private static void requireAnswerable(InterviewSession session, int turnNumber) {
        if (session.getStatus() != InterviewStatus.IN_PROGRESS) {
            throw new InvalidStateTransitionException(session.getStatus() == InterviewStatus.EXPIRED
                    ? "Mülakat oturumunun süresi doldu; yeni bir oturum başlatabilirsiniz."
                    : "Mülakat oturumu tamamlandı; cevap gönderilemez.");
        }
        InterviewTurn current = currentTurn(session);
        if (turnNumber != session.getCurrentTurn() || current.isAnswered()) {
            throw new DuplicateResourceException("Bu tur zaten cevaplandı veya sırası gelmedi. Beklenen tur: "
                    + session.getCurrentTurn() + ".");
        }
    }

    private static InterviewTurn currentTurn(InterviewSession session) {
        return session.getTurns().stream()
                .filter(t -> t.getTurnNumber() == session.getCurrentTurn())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Oturum " + session.getId() + " için mevcut tur yok"));
    }

    private static InterviewTurn newTurn(int number, DifficultyLevel difficulty, InterviewQuestionResult question) {
        InterviewTurn turn = new InterviewTurn();
        turn.setTurnNumber(number);
        turn.setDifficulty(difficulty);
        turn.setQuestionText(question.text());
        turn.setReferencedCvProject(truncate(question.referencedCvProject(), PROJECT_MAX_LENGTH));
        return turn;
    }

    // =====================================================================
    // Görüntüleme ve paylaşım
    // =====================================================================

    /**
     * Oturum raporu (Bölüm 7): aday kendi oturumunu; İK kendi ilanındaki başvuruya ait ve paylaşılmış oturumu görür.
     * Süresi dolmuş aktif oturum okunurken EXPIRED yapılır (zamanlanmış işi beklemeden doğru durum görünsün).
     */
    @Transactional
    public InterviewSessionResponse getSession(Long sessionId, UserPrincipal principal) {
        InterviewSession session = ownershipGuard.requireSessionView(sessionId, principal);
        expireIfDue(session);
        return mapper.toSessionResponse(session);
    }

    /**
     * Başvuruya ait oturumlar, en yeniden eskiye. Aday kendi başvurusunun tüm oturumlarını;
     * İK kendi ilanındaki başvurunun yalnızca paylaşılmış oturumlarını görür.
     */
    @Transactional
    public List<InterviewSessionResponse> listForApplication(Long applicationId, UserPrincipal principal) {
        boolean recruiter = principal.isRecruiter();
        Application app = recruiter
                ? ownershipGuard.requireRecruiterOwnedApplication(applicationId, principal)
                : ownershipGuard.requireCandidateOwnedApplication(applicationId, principal);
        return sessionRepository.findByApplicationIdOrderByStartedAtDesc(app.getId()).stream()
                .filter(session -> !recruiter || session.isSharedWithRecruiter())
                .map(session -> {
                    expireIfDue(session);
                    return mapper.toSessionResponse(session);
                })
                .toList();
    }

    /**
     * Raporu ilan sahibi İK ile paylaşır veya paylaşımı geri alır. Yalnızca tamamlanmış oturum paylaşılabilir
     * (yarım kalmış oturumda genel skor ve değerlendirme yoktur); paylaşımı geri almak her zaman mümkündür.
     */
    @Transactional
    public InterviewSessionResponse share(Long sessionId, UserPrincipal principal, boolean shared) {
        InterviewSession session = ownershipGuard.requireCandidateOwnedSession(sessionId, principal);
        if (shared && session.getStatus() != InterviewStatus.COMPLETED) {
            throw new BusinessRuleException("Yalnızca tamamlanmış mülakat raporu paylaşılabilir.");
        }
        session.setSharedWithRecruiter(shared);
        sessionRepository.flush();
        return mapper.toSessionResponse(session);
    }

    // =====================================================================
    // Süre dolumu
    // =====================================================================

    /** Süresi dolmuş aktif oturumları dakikada bir EXPIRED yapar. */
    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    public void expireSessionsJob() {
        int count = transactionTemplate.execute(status -> expireDueSessions());
        if (count > 0) {
            log.info("{} mülakat oturumunun süresi doldu", count);
        }
    }

    private int expireDueSessions() {
        return sessionRepository.expireDue(clock.instant(), InterviewStatus.IN_PROGRESS, InterviewStatus.EXPIRED);
    }

    /** Oturum aktif ve süresi geçmişse EXPIRED yapar. */
    private boolean expireIfDue(InterviewSession session) {
        if (session.getStatus() == InterviewStatus.IN_PROGRESS && session.getExpiresAt() != null
                && session.getExpiresAt().isBefore(clock.instant())) {
            session.setStatus(InterviewStatus.EXPIRED);
            return true;
        }
        return false;
    }

    private static InvalidStateTransitionException expiredException() {
        return new InvalidStateTransitionException("Mülakat oturumunun süresi doldu; yeni bir oturum başlatabilirsiniz.");
    }

    // =====================================================================
    // Puanlama kuralları
    // =====================================================================

    /** Bölüm 6.6: >= 80 bir kademe yukarı, 50–79 aynı, < 50 bir kademe aşağı. */
    static DifficultyLevel nextDifficulty(DifficultyLevel current, int score) {
        if (score >= HARDER_THRESHOLD) {
            return current.harder();
        }
        return score < EASIER_THRESHOLD ? current.easier() : current;
    }

    /**
     * Zorluk ağırlıklı ortalama: her turun puanı zorluk katsayısıyla çarpılır (EASY 0.8, MEDIUM 1.0, HARD 1.2),
     * çarpımların ortalaması alınır ve 0–100 aralığına sınırlanır (zor sorularda tam puan 100'ü aşabilir).
     */
    static int overallScore(List<InterviewTurn> turns) {
        double average = turns.stream()
                .filter(t -> t.getAiScore() != null)
                .mapToDouble(t -> t.getAiScore() * weight(t.getDifficulty()))
                .average()
                .orElse(0);
        return (int) Math.max(0, Math.min(100, Math.round(average)));
    }

    static double weight(DifficultyLevel difficulty) {
        return switch (difficulty) {
            case EASY -> 0.8;
            case MEDIUM -> 1.0;
            case HARD -> 1.2;
        };
    }

    private static List<String> nullSafe(List<String> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    /** Oturum açılırken transaction dışına taşınan veri. */
    private record StartInput(String cvText, JobContext job) {
    }

    /** Cevap değerlendirilirken transaction dışına taşınan veri; {@code version} yazmada çakışma kontrolü içindir. */
    private record AnswerInput(long version, String cvText, JobContext job, int turnNumber, DifficultyLevel difficulty,
                               String question, List<PreviousTurn> previousTurns) {
    }
}
