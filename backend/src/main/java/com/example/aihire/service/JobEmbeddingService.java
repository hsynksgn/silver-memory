package com.example.aihire.service;

import com.example.aihire.config.AsyncConfig;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.repository.JobPostingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;

/**
 * İlan embedding'lerini arka planda üretir (Senaryo 1: "İlan kaydedilirken arka planda embedding üretilir").
 * <p>
 * Akış: ilan kaydedilir/güncellenir ve {@code embedding = NULL} yapılır → commit sonrası iş kuyruğa alınır →
 * metin AI'a gönderilir (transaction dışında) → sonuç kısa bir transaction'da yazılır.
 * <ul>
 *   <li><b>Yarış koruması:</b> vektör hesaplanırken ilan tekrar güncellenmişse eski metnin vektörü
 *       yazılmaz; yeni güncellemenin kendi işi doğru vektörü yazar.</li>
 *   <li><b>Telafi:</b> AI hatası, kuyruk dolması veya sunucunun yeniden başlaması durumunda embedding'i boş
 *       kalan ilanlar 10 dakikada bir tamamlanır. Embedding'i olmayan ilan önerilerde görünmez ama
 *       listelenir ve başvuru alır.</li>
 * </ul>
 */
@Service
public class JobEmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(JobEmbeddingService.class);

    private final JobPostingRepository jobPostingRepository;
    private final EmbeddingService embeddingService;
    private final TransactionTemplate transactionTemplate;
    private final TaskExecutor executor;

    public JobEmbeddingService(JobPostingRepository jobPostingRepository, EmbeddingService embeddingService,
                               TransactionTemplate transactionTemplate,
                               @Qualifier(AsyncConfig.ANALYSIS_EXECUTOR) TaskExecutor executor) {
        this.jobPostingRepository = jobPostingRepository;
        this.embeddingService = embeddingService;
        this.transactionTemplate = transactionTemplate;
        this.executor = executor;
    }

    /**
     * İlanın embedding'ini commit sonrasında arka planda üretir. Kuyruk doluysa iş atlanır; telafi işi
     * daha sonra tamamlar (ilan kaydı bu yüzden başarısız olmaz).
     */
    public void refreshAfterCommit(Long jobId) {
        AfterCommit.run(() -> {
            try {
                executor.execute(() -> refresh(jobId));
            } catch (TaskRejectedException e) {
                log.warn("İlan {} embedding işi kuyruk dolu olduğu için ertelendi", jobId);
            }
        });
    }

    /**
     * Embedding'i boş kalan ilanları tamamlar (ilk çalışma açılıştan 1 dk sonra).
     * AI çağrıları zamanlayıcı iş parçacığında DEĞİL analiz havuzunda yapılır; zamanlayıcı tek iş
     * parçacıklıdır ve burada beklemek SSE heartbeat'ini geciktirirdi.
     */
    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT10M")
    public void backfillMissing() {
        List<JobPosting> jobs = jobPostingRepository.findTop20ByEmbeddingIsNullOrderByIdAsc();
        for (JobPosting job : jobs) {
            Long jobId = job.getId();
            try {
                executor.execute(() -> refresh(jobId));
            } catch (TaskRejectedException e) {
                return; // kuyruk dolu; kalanlar bir sonraki çalışmada denenir
            }
        }
    }

    /**
     * Tek bir ilanın embedding'ini üretip yazar. Hata asla dışarı fırlatılmaz (arka plan işi).
     *
     * @return vektör yazıldıysa true
     */
    boolean refresh(Long jobId) {
        try {
            Optional<String> text = jobPostingRepository.findById(jobId).map(j -> EmbeddingService.jobText(JobContext.from(j)));
            if (text.isEmpty()) {
                return false; // ilan bu arada silinmiş
            }
            float[] vector = embeddingService.embedDocument(text.get());
            Boolean written = transactionTemplate.execute(status -> jobPostingRepository.findById(jobId)
                    // Metin değiştiyse bu vektör eskidir; yeni güncellemenin işi yazacak
                    .filter(job -> EmbeddingService.jobText(JobContext.from(job)).equals(text.get()))
                    .map(job -> {
                        job.setEmbedding(vector);
                        return true;
                    })
                    .orElse(false));
            return Boolean.TRUE.equals(written);
        } catch (RuntimeException e) {
            log.warn("İlan {} için embedding üretilemedi: {}", jobId, e.getMessage());
            return false;
        }
    }
}
