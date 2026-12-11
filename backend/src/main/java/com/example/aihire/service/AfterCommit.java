package com.example.aihire.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Bir işi, içinde bulunulan transaction başarıyla commit edildikten SONRA çalıştırır.
 * <p>
 * Neden gerekli:
 * <ul>
 *   <li><b>Async analiz:</b> iş parçacığı başvuruyu commit'ten önce okumaya çalışırsa kaydı bulamaz.</li>
 *   <li><b>Cache temizleme:</b> commit'ten önce silinen cache, eşzamanlı bir okuma tarafından eski veriyle
 *       yeniden doldurulabilir ve TTL boyunca eski değer görünür.</li>
 *   <li><b>SSE / dosya silme:</b> transaction geri alınırsa (rollback) bildirim gitmemeli, dosya silinmemelidir.</li>
 * </ul>
 * Aktif bir transaction yoksa iş hemen çalıştırılır. Commit sonrası işteki hata commit edilmiş veriyi
 * geri alamayacağı için yalnızca loglanır.
 */
public final class AfterCommit {

    private static final Logger log = LoggerFactory.getLogger(AfterCommit.class);

    private AfterCommit() {
    }

    /** İşi commit sonrasına erteler (transaction yoksa hemen çalıştırır). */
    public static void run(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    runSafely(task);
                }
            });
        } else {
            task.run();
        }
    }

    /** Yalnızca transaction geri alınırsa çalışır (örn. kaydedilmiş ama başvurusu oluşmamış dosyayı silmek). */
    public static void onRollback(Runnable task) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        runSafely(task);
                    }
                }
            });
        }
    }

    private static void runSafely(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            log.error("Commit sonrası iş başarısız oldu", e);
        }
    }
}
