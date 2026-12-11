package com.example.aihire.service;

import com.example.aihire.entity.Application;
import com.example.aihire.entity.BatchUploadItem;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.BatchItemStatus;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.BatchUploadItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;

/**
 * Sunucu yeniden başladığında yarım kalan arka plan işlerini sonuçlandırır.
 * <p>
 * Analiz kuyruğu bellektedir; sunucu kapanınca kuyruktaki/işlenen başvurular {@code PROCESSING}'de,
 * toplu yükleme dosyaları {@code PENDING}'de sonsuza kadar asılı kalırdı (aday yeniden analiz de
 * isteyemezdi, çünkü bu yalnızca FAILED için mümkün). Açılışta bunlar FAILED yapılır; kullanıcı
 * yeniden analiz isteyebilir. Yeniden başlatma kullanıcının hatası olmadığı için deneme hakkından düşülmez.
 * <p>
 * Tek sunucu (instance) varsayımıyla çalışır (Bölüm 6.7 notu ile aynı).
 */
@Service
public class AnalysisRecoveryService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisRecoveryService.class);

    static final String INTERRUPTED_MESSAGE = "Sunucu yeniden başlatıldığı için analiz yarım kaldı. Yeniden analiz deneyebilirsiniz.";

    private final ApplicationRepository applicationRepository;
    private final BatchUploadItemRepository itemRepository;
    private final AsyncAnalysisService asyncAnalysisService;
    private final BatchProgressTracker batchProgressTracker;
    private final TransactionTemplate transactionTemplate;

    public AnalysisRecoveryService(ApplicationRepository applicationRepository, BatchUploadItemRepository itemRepository,
                                   AsyncAnalysisService asyncAnalysisService, BatchProgressTracker batchProgressTracker,
                                   TransactionTemplate transactionTemplate) {
        this.applicationRepository = applicationRepository;
        this.itemRepository = itemRepository;
        this.asyncAnalysisService = asyncAnalysisService;
        this.batchProgressTracker = batchProgressTracker;
        this.transactionTemplate = transactionTemplate;
    }

    /** Uygulama hazır olduğunda (istek kabul etmeden hemen önce) çalışır. */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverInterruptedWork() {
        try {
            List<Long> stuck = transactionTemplate.execute(status -> applicationRepository.findByStatus(ApplicationStatus.PROCESSING)
                    .stream().map(Application::getId).toList());
            // Başvuru FAILED yapılırken bağlı batch dosyası da sayılır (AsyncAnalysisService üzerinden)
            stuck.forEach(id -> asyncAnalysisService.fail(id, INTERRUPTED_MESSAGE, false));

            // Hâlâ PENDING kalan dosyalar: ya başvurusu hiç oluşmadı (PDF işlenirken kesildi) ya da analiz
            // bitti ama sayaç yazılmadan kesildi
            List<PendingItem> pendingItems = transactionTemplate.execute(status -> itemRepository.findByStatus(BatchItemStatus.PENDING)
                    .stream().map(PendingItem::of).toList());
            for (PendingItem item : pendingItems) {
                if (item.applicationStatus() == null) {
                    batchProgressTracker.record(item.itemId(), BatchItemStatus.FAILED, INTERRUPTED_MESSAGE,
                            BatchProgressTracker.Outcome.FAILED);
                } else if (item.applicationStatus() != ApplicationStatus.PROCESSING) {
                    batchProgressTracker.record(item.itemId(), BatchItemStatus.PROCESSED, null,
                            item.applicationStatus() == ApplicationStatus.FAILED
                                    ? BatchProgressTracker.Outcome.FAILED : BatchProgressTracker.Outcome.COMPLETED);
                }
            }

            if (!stuck.isEmpty() || !pendingItems.isEmpty()) {
                log.warn("Yarım kalan {} analiz ve {} toplu yükleme dosyası FAILED olarak işaretlendi", stuck.size(), pendingItems.size());
            }
        } catch (RuntimeException e) {
            // Kurtarma başarısız olsa bile uygulama açılmalı
            log.error("Yarım kalan işler kurtarılamadı", e);
        }
    }

    /** PENDING dosya ve (varsa) başvurusunun durumu; transaction dışına entity taşınmaz. */
    private record PendingItem(Long itemId, ApplicationStatus applicationStatus) {
        static PendingItem of(BatchUploadItem item) {
            return new PendingItem(item.getId(), item.getApplication() == null ? null : item.getApplication().getStatus());
        }
    }
}
