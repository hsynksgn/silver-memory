package com.example.aihire.service;

import com.example.aihire.dto.response.BatchProgressPayload;
import com.example.aihire.entity.BatchUpload;
import com.example.aihire.enums.BatchItemStatus;
import com.example.aihire.enums.SseEventType;
import com.example.aihire.repository.BatchUploadItemRepository;
import com.example.aihire.repository.BatchUploadRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

/**
 * Toplu yüklemede bir dosyanın sonucunu kaydeder, sayaçları artırır ve İK'ya SSE ile ilerleme gönderir.
 * <p>
 * Her dosya tam olarak BİR kez sayılır: dosya kaydı yalnızca {@code PENDING} iken sonuçlandırılabilir
 * ({@code finishPending}). Böylece örneğin bir başvuru batch sürerken yeniden analiz edilse bile sayaç
 * ikinci kez artmaz ve batch erken bitmez. Sayaçlar paralel iş parçacıklarından güvenle güncellensin diye
 * veritabanında atomik olarak artırılır.
 */
@Component
public class BatchProgressTracker {

    /** Sayaçlarda hangi kutuya yazılacağı. */
    public enum Outcome { COMPLETED, FAILED, DUPLICATE }

    private final BatchUploadRepository batchUploadRepository;
    private final BatchUploadItemRepository itemRepository;
    private final SseNotificationService sseNotificationService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public BatchProgressTracker(BatchUploadRepository batchUploadRepository, BatchUploadItemRepository itemRepository,
                                SseNotificationService sseNotificationService, PlatformTransactionManager transactionManager,
                                Clock clock) {
        this.batchUploadRepository = batchUploadRepository;
        this.itemRepository = itemRepository;
        this.sseNotificationService = sseNotificationService;
        // REQUIRES_NEW: bu sınıf commit sonrası geri çağrılardan (afterCommit) da çağrılır. O anda biten
        // transaction hâlâ iş parçacığına bağlıdır; REQUIRED ile ona "katılınır" ve gerçek bir transaction
        // açılmaz (yazma sorguları "No active transaction" hatası verir). Her zaman kendi transaction'ı açılır.
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /**
     * Dosyanın sonucunu kaydeder (kendi transaction'ında).
     *
     * @param itemStatus   dosyanın yeni durumu (PROCESSED, FAILED, DUPLICATE)
     * @param errorMessage dosya düzeyindeki hata (yalnızca başvuru oluşamadıysa); analiz hatası başvuruda durur
     * @param outcome      sayaçta hangi kutunun artacağı
     */
    public void record(Long itemId, BatchItemStatus itemStatus, String errorMessage, Outcome outcome) {
        transactionTemplate.executeWithoutResult(status -> {
            if (itemRepository.finishPending(itemId, itemStatus, errorMessage, clock.instant()) == 0) {
                return; // bu dosya zaten sayıldı
            }
            Long batchId = itemRepository.findById(itemId).orElseThrow().getBatch().getId();
            batchUploadRepository.incrementCounts(batchId,
                    outcome == Outcome.COMPLETED ? 1 : 0,
                    outcome == Outcome.FAILED ? 1 : 0,
                    outcome == Outcome.DUPLICATE ? 1 : 0);
            boolean finishedNow = batchUploadRepository.finishIfComplete(batchId, clock.instant()) == 1;

            // Güncel sayaçlar (modifying sorgular persistence context'i temizlediği için taze okunur)
            BatchUpload batch = batchUploadRepository.findById(batchId).orElseThrow();
            Long recruiterId = batch.getRecruiter().getId();
            BatchProgressPayload payload = new BatchProgressPayload(batch.getId(), batch.getJob().getId(),
                    batch.getCompletedCount(), batch.getFailedCount(), batch.getDuplicateCount(),
                    batch.getTotalFiles(), batch.getStatus());
            AfterCommit.run(() -> {
                sseNotificationService.send(recruiterId, SseEventType.BATCH_PROGRESS, payload);
                if (finishedNow) {
                    sseNotificationService.send(recruiterId, SseEventType.BATCH_COMPLETED, payload);
                }
            });
        });
    }
}
