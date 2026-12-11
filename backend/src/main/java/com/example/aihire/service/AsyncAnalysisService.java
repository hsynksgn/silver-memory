package com.example.aihire.service;

import com.example.aihire.config.AsyncConfig;
import com.example.aihire.config.CacheConfig;
import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.ApplicationEventPayload;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.BatchUploadItem;
import com.example.aihire.enums.AiOperation;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.BatchItemStatus;
import com.example.aihire.enums.SseEventType;
import com.example.aihire.exception.AiResponseValidationException;
import com.example.aihire.exception.ApiException;
import com.example.aihire.mapper.ApplicationMapper;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.BatchUploadItemRepository;
import com.example.aihire.statemachine.ApplicationStatusTransitions;
import com.example.aihire.statemachine.TransitionActor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.util.List;
import java.util.function.Consumer;

/**
 * Başvuruların arka planda AI analizi (Senaryo 2.2, Bölüm 6).
 * <p>
 * Akış: (1) kısa okuma transaction'ı ile gereken veri alınır → (2) CV maskelenir, Gemini analizi ve
 * embedding transaction DIŞINDA yapılır (dakikalar sürebilir; bu sürede veritabanı bağlantısı tutulmaz)
 * → (3) sonuç kısa bir yazma transaction'ında kaydedilir → (4) commit sonrası SSE bildirimi, cache
 * temizliği ve (toplu yüklemedeyse) batch ilerlemesi.
 * <ul>
 *   <li>Durum değişikliği {@link ApplicationStatusTransitions} ile doğrulanır (PROCESSING → ANALYZED/FAILED).</li>
 *   <li>Analiz sürerken aday başvuruyu geri çekerse (WITHDRAWN) sonuç yazılmaz.</li>
 *   <li>Her analiz {@code analysis_attempts}'i bir artırır (en fazla 3 deneme kuralı için).</li>
 *   <li>Kuyruk doluysa başvuru hemen FAILED yapılır; PROCESSING'de asılı kalmaz.</li>
 * </ul>
 * {@code @Async} yerine yürütücü açıkça kullanılır: kuyruğa alma commit sonrasına ertelenebilir ve
 * testlerde senkron bir yürütücü verilebilir.
 */
@Service
public class AsyncAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AsyncAnalysisService.class);

    static final String BUSY_MESSAGE = "Sistem şu anda yoğun olduğu için analiz başlatılamadı. Yeniden analiz deneyebilirsiniz.";
    static final String INVALID_AI_MESSAGE = "Yapay zekâ servisinden geçerli bir analiz alınamadı. Yeniden analiz deneyebilirsiniz.";
    static final String SAVE_FAILED_MESSAGE = "Analiz tamamlandı ancak sonuç kaydedilemedi. Yeniden analiz deneyebilirsiniz.";
    static final String UNEXPECTED_MESSAGE = "Analiz sırasında beklenmeyen bir hata oluştu. Yeniden analiz deneyebilirsiniz.";

    private static final int NAME_MAX_LENGTH = 100;

    private final ApplicationRepository applicationRepository;
    private final BatchUploadItemRepository itemRepository;
    private final GeminiService geminiService;
    private final EmbeddingService embeddingService;
    private final PiiMaskingService piiMaskingService;
    private final SseNotificationService sseNotificationService;
    private final BatchProgressTracker batchProgressTracker;
    private final CacheService cacheService;
    private final ApplicationMapper applicationMapper;
    private final TransactionTemplate transactionTemplate;
    private final TaskExecutor executor;
    private final Clock clock;

    public AsyncAnalysisService(ApplicationRepository applicationRepository, BatchUploadItemRepository itemRepository,
                                GeminiService geminiService, EmbeddingService embeddingService,
                                PiiMaskingService piiMaskingService, SseNotificationService sseNotificationService,
                                BatchProgressTracker batchProgressTracker, CacheService cacheService,
                                ApplicationMapper applicationMapper, PlatformTransactionManager transactionManager,
                                @Qualifier(AsyncConfig.ANALYSIS_EXECUTOR) TaskExecutor executor, Clock clock) {
        this.applicationRepository = applicationRepository;
        this.itemRepository = itemRepository;
        this.geminiService = geminiService;
        this.embeddingService = embeddingService;
        this.piiMaskingService = piiMaskingService;
        this.sseNotificationService = sseNotificationService;
        this.batchProgressTracker = batchProgressTracker;
        this.cacheService = cacheService;
        this.applicationMapper = applicationMapper;
        // REQUIRES_NEW: bu sınıf commit sonrası geri çağrılardan (afterCommit) da çağrılır. O anda biten
        // transaction hâlâ iş parçacığına bağlıdır; REQUIRED ile ona "katılınır" ve gerçek bir transaction
        // açılmaz (yazma sorguları "No active transaction" hatası verir). Her zaman kendi transaction'ı açılır.
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.executor = executor;
        this.clock = clock;
    }

    /**
     * Analizi, içinde bulunulan transaction commit edildikten sonra kuyruğa alır
     * (iş parçacığı henüz commit edilmemiş başvuruyu okuyamaz).
     */
    public void submitAfterCommit(Long applicationId) {
        AfterCommit.run(() -> submit(applicationId));
    }

    /** Analizi kuyruğa alır; kuyruk doluysa başvuruyu FAILED yapar. */
    void submit(Long applicationId) {
        try {
            executor.execute(() -> analyze(applicationId));
        } catch (TaskRejectedException e) {
            log.warn("Başvuru {} analizi kuyruk dolu olduğu için başlatılamadı", applicationId);
            // Hiç çalışmadığı için deneme sayılmaz
            fail(applicationId, BUSY_MESSAGE, false);
        }
    }

    /**
     * Başvuruyu analiz eder (çağıran iş parçacığında). Hata asla dışarı fırlatılmaz; sonuç FAILED olarak yazılır.
     */
    public void analyze(Long applicationId) {
        AnalysisInput input = transactionTemplate.execute(status -> applicationRepository.findDetailById(applicationId)
                .filter(app -> app.getStatus() == ApplicationStatus.PROCESSING)
                .map(app -> new AnalysisInput(app.getCvRawText(), JobContext.from(app.getJob())))
                .orElse(null));
        if (input == null) {
            return; // silinmiş, geri çekilmiş veya başka bir iş tarafından zaten sonuçlandırılmış
        }
        try {
            String masked = piiMaskingService.mask(input.cvText());
            AiAnalysisResult result = geminiService.analyze(masked, input.job(), AiOperation.CV_ANALYSIS);
            float[] embedding = embeddingService.embedDocument(masked);
            complete(applicationId, ApplicationStatus.ANALYZED, app -> applyResult(app, result, embedding, input.job()), true);
        } catch (RuntimeException e) {
            fail(applicationId, userMessage(e), true);
        }
    }

    /** Başvuruyu FAILED yapar (kullanıcıya gösterilebilir mesajla). */
    void fail(Long applicationId, String message, boolean countAttempt) {
        complete(applicationId, ApplicationStatus.FAILED, app -> app.setErrorMessage(message), countAttempt);
    }

    /**
     * Sonucu kısa bir transaction'da yazar ve commit sonrası bildirimleri planlar.
     * Optimistic lock çakışmasında (örn. aynı anda geri çekme) bir kez yeniden okunup denenir.
     */
    private void complete(Long applicationId, ApplicationStatus target, Consumer<Application> changes, boolean countAttempt) {
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                transactionTemplate.executeWithoutResult(status -> write(applicationId, target, changes, countAttempt));
                return;
            } catch (ObjectOptimisticLockingFailureException e) {
                log.info("Başvuru {} sonucu yazılırken eşzamanlı değişiklik, yeniden deneniyor", applicationId);
            } catch (RuntimeException e) {
                log.error("Başvuru {} analiz sonucu kaydedilemedi", applicationId, e);
                break;
            }
        }
        // Başarılı sonuç yazılamadıysa başvuru PROCESSING'de asılı kalmamalı: aday ancak FAILED bir başvuruyu
        // yeniden analize gönderebilir. FAILED yazımı da başarısız olursa (veritabanı tamamen erişilemez)
        // yapılacak bir şey kalmaz; açılıştaki kurtarma işi sonuçlandırır.
        if (target == ApplicationStatus.ANALYZED) {
            fail(applicationId, SAVE_FAILED_MESSAGE, countAttempt);
        }
    }

    private void write(Long applicationId, ApplicationStatus target, Consumer<Application> changes, boolean countAttempt) {
        Application app = applicationRepository.findDetailById(applicationId).orElse(null);
        if (app == null || app.getStatus() != ApplicationStatus.PROCESSING) {
            return; // analiz sürerken geri çekildi veya silindi: sonuç yazılmaz
        }
        ApplicationStatusTransitions.validate(app.getStatus(), target, TransitionActor.SYSTEM);
        changes.accept(app);
        app.setStatus(target);
        if (countAttempt) {
            app.setAnalysisAttempts(app.getAnalysisAttempts() + 1);
        }
        applicationRepository.flush(); // optimistic lock çakışması burada, transaction içinde ortaya çıksın

        Long jobId = app.getJob().getId();
        Long recipientId = app.getCandidate() != null ? app.getCandidate().getId() : app.getJob().getRecruiter().getId();
        ApplicationEventPayload payload = new ApplicationEventPayload(app.getId(), jobId, app.getJob().getTitle(),
                app.getStatus(), app.getAiMatchScore(), app.getErrorMessage());
        SseEventType event = target == ApplicationStatus.ANALYZED ? SseEventType.APPLICATION_ANALYZED : SseEventType.APPLICATION_FAILED;

        cacheService.evictAfterCommit(CacheConfig.JOB_STATS, jobId);
        AfterCommit.run(() -> sseNotificationService.send(recipientId, event, payload));
        if (app.getBatch() != null) {
            Long applicationIdForItem = app.getId();
            BatchProgressTracker.Outcome outcome = target == ApplicationStatus.ANALYZED
                    ? BatchProgressTracker.Outcome.COMPLETED : BatchProgressTracker.Outcome.FAILED;
            // Batch sayacı ayrı transaction'da: başvuru sonucu commit edildikten sonra
            AfterCommit.run(() -> itemRepository.findByApplicationId(applicationIdForItem)
                    .map(BatchUploadItem::getId)
                    .ifPresent(itemId -> batchProgressTracker.record(itemId, BatchItemStatus.PROCESSED, null, outcome)));
        }
    }

    private void applyResult(Application app, AiAnalysisResult result, float[] embedding, JobContext job) {
        app.setAiMatchScore(result.matchScore());
        app.setAiScoreRationale(result.scoreRationale());
        app.setAiMatchedSkills(List.copyOf(result.matchedSkills()));
        app.setAiStrengths(List.copyOf(result.strengths()));
        app.setAiMissingSkills(List.copyOf(result.missingSkills()));
        app.setAiSummary(result.summary());
        app.setCareerRoadmap(applicationMapper.toRoadmapEntities(result.careerRoadmap()));
        app.setProjectVerificationQuestions(List.copyOf(result.projectVerificationQuestions()));
        // Prompt injection şüphesi: skor yüksek ama yetkinlikler örtüşmüyor → İK uyarılır, sonuç yine kaydedilir
        app.setSuspiciousScore(AiResponseValidator.isSuspiciousScore(
                result.matchScore(), result.matchedSkills(), job.requiredSkills()));
        app.setAiModelVersion(truncate(geminiService.modelName(), 50));
        app.setCvEmbedding(embedding);
        app.setAnalyzedAt(clock.instant());
        app.setErrorMessage(null);
        // İK yüklemesinde aday adı CV'den (AI) çıkarılır; bulunamazsa dosya adından gelen geçici ad kalır
        if (app.getSource() == ApplicationSource.RECRUITER_UPLOAD
                && result.candidateName() != null && !result.candidateName().isBlank()) {
            app.setCandidateFullName(truncate(result.candidateName().strip(), NAME_MAX_LENGTH));
        }
    }

    /**
     * Hatayı kullanıcıya gösterilebilir mesaja çevirir. İş hatalarının mesajları zaten Türkçe ve güvenlidir;
     * doğrulama hatalarının teknik ayrıntısı ve beklenmeyen hatalar gizlenir.
     */
    static String userMessage(RuntimeException e) {
        if (e instanceof AiResponseValidationException) {
            return INVALID_AI_MESSAGE;
        }
        if (e instanceof ApiException) {
            return e.getMessage();
        }
        log.error("Beklenmeyen analiz hatası", e);
        return UNEXPECTED_MESSAGE;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    /** Analiz için transaction dışına taşınan veri (entity değil; lazy alanlara erişilmez). */
    private record AnalysisInput(String cvText, JobContext job) {
    }
}
