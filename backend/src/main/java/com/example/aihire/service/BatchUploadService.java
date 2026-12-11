package com.example.aihire.service;

import com.example.aihire.config.AppProperties;
import com.example.aihire.config.AsyncConfig;
import com.example.aihire.config.CacheConfig;
import com.example.aihire.dto.response.BatchUploadResponse;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.BatchUpload;
import com.example.aihire.entity.BatchUploadItem;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.BatchItemStatus;
import com.example.aihire.exception.ApiException;
import com.example.aihire.exception.BadRequestException;
import com.example.aihire.exception.BusinessRuleException;
import com.example.aihire.mapper.ApplicationMapper;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.BatchUploadItemRepository;
import com.example.aihire.repository.BatchUploadRepository;
import com.example.aihire.repository.JobPostingRepository;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.security.OwnershipGuard;
import com.example.aihire.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * İK'nın toplu CV yüklemesi (Senaryo 1.2).
 * <ol>
 *   <li>İstek anında: rıza beyanı, dosya sayısı (1–15) ve ilan sahipliği kontrol edilir; dosyaların baytları
 *       okunur (istek bitince geçici multipart dosyaları silinir) ve batch + dosya kayıtları oluşturulup
 *       {@code 202 Accepted} döner.</li>
 *   <li>Arka planda, dosya başına bir iş: PDF doğrulama → tekrar kontrolü ({@code cv_hash}) → dosyanın
 *       saklanması → {@code RECRUITER_UPLOAD} başvurusu → AI analizi. Paralellik analiz havuzu (4–8 iş
 *       parçacığı) ve Gemini eşzamanlılık sınırıyla (4) sınırlıdır.</li>
 *   <li>Her dosyanın sonucu {@link BatchProgressTracker} ile sayılır ve SSE {@code BATCH_PROGRESS} gönderilir.</li>
 * </ol>
 * İK yüklemeleri hiçbir zaman yetenek havuzuna girmez ({@code talent_pool_consent=false}, Bölüm 6.11).
 */
@Service
public class BatchUploadService {

    private static final Logger log = LoggerFactory.getLogger(BatchUploadService.class);

    static final String DUPLICATE_MESSAGE = "Bu CV bu ilana daha önce yüklenmiş; atlandı.";

    private final BatchUploadRepository batchUploadRepository;
    private final BatchUploadItemRepository itemRepository;
    private final ApplicationRepository applicationRepository;
    private final JobPostingRepository jobPostingRepository;
    private final UserRepository userRepository;
    private final OwnershipGuard ownershipGuard;
    private final PdfService pdfService;
    private final FileStorageService fileStorageService;
    private final AsyncAnalysisService asyncAnalysisService;
    private final BatchProgressTracker batchProgressTracker;
    private final CacheService cacheService;
    private final ApplicationMapper applicationMapper;
    private final TransactionTemplate transactionTemplate;
    private final TaskExecutor executor;
    private final Clock clock;
    private final int maxFiles;

    public BatchUploadService(BatchUploadRepository batchUploadRepository, BatchUploadItemRepository itemRepository,
                              ApplicationRepository applicationRepository, JobPostingRepository jobPostingRepository,
                              UserRepository userRepository, OwnershipGuard ownershipGuard, PdfService pdfService,
                              FileStorageService fileStorageService, AsyncAnalysisService asyncAnalysisService,
                              BatchProgressTracker batchProgressTracker, CacheService cacheService,
                              ApplicationMapper applicationMapper, TransactionTemplate transactionTemplate,
                              @Qualifier(AsyncConfig.ANALYSIS_EXECUTOR) TaskExecutor executor, Clock clock,
                              AppProperties properties) {
        this.batchUploadRepository = batchUploadRepository;
        this.itemRepository = itemRepository;
        this.applicationRepository = applicationRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.userRepository = userRepository;
        this.ownershipGuard = ownershipGuard;
        this.pdfService = pdfService;
        this.fileStorageService = fileStorageService;
        this.asyncAnalysisService = asyncAnalysisService;
        this.batchProgressTracker = batchProgressTracker;
        this.cacheService = cacheService;
        this.applicationMapper = applicationMapper;
        this.transactionTemplate = transactionTemplate;
        this.executor = executor;
        this.clock = clock;
        this.maxFiles = properties.batch().maxFiles();
    }

    /**
     * Toplu yüklemeyi başlatır ve hemen döner (dosyalar arka planda işlenir).
     *
     * @param consentDeclared İK'nın "adayların açık rızası alınmıştır" beyanı (zorunlu)
     */
    public BatchUploadResponse upload(UserPrincipal principal, Long jobId, List<MultipartFile> files, boolean consentDeclared) {
        if (!consentDeclared) {
            throw new BadRequestException("Toplu yükleme için adayların kişisel verilerinin işlenmesine açık rıza "
                    + "verdiğini beyan etmelisiniz.");
        }
        List<MultipartFile> nonNull = files == null ? List.of() : files.stream().filter(f -> f != null).toList();
        if (nonNull.isEmpty()) {
            throw new BadRequestException("En az bir PDF dosyası yükleyin.");
        }
        if (nonNull.size() > maxFiles) {
            throw new BadRequestException("Tek seferde en fazla " + maxFiles + " dosya yüklenebilir.");
        }
        JobPosting job = ownershipGuard.requireOwnedJob(jobId, principal);
        if (!job.isActive()) {
            throw new BusinessRuleException("Kapalı bir ilana CV yüklenemez. Önce ilanı yeniden açın.");
        }
        List<Upload> uploads = readAll(nonNull);

        record Created(BatchUpload batch, List<BatchUploadItem> items) {
        }
        Created created = transactionTemplate.execute(status -> {
            BatchUpload batch = new BatchUpload();
            batch.setRecruiter(userRepository.getReferenceById(principal.id()));
            batch.setJob(jobPostingRepository.getReferenceById(jobId));
            batch.setTotalFiles(uploads.size());
            batch.setConsentDeclaredAt(clock.instant());
            batchUploadRepository.save(batch);
            List<BatchUploadItem> items = new ArrayList<>();
            for (Upload upload : uploads) {
                BatchUploadItem item = new BatchUploadItem();
                item.setBatch(batch);
                item.setFileName(upload.fileName());
                items.add(item);
            }
            itemRepository.saveAll(items);
            batchUploadRepository.flush();
            for (int i = 0; i < items.size(); i++) {
                ItemTask task = new ItemTask(items.get(i).getId(), jobId, principal.id(), uploads.get(i));
                AfterCommit.run(() -> submit(task));
            }
            return new Created(batch, items);
        });
        return toResponse(created.batch(), created.items());
    }

    /** Batch'in güncel durumu ve dosya bazında sonuçlar (yalnızca sahibi İK). */
    public BatchUploadResponse getBatch(Long batchId, UserPrincipal principal) {
        return transactionTemplate.execute(status -> {
            BatchUpload batch = ownershipGuard.requireOwnedBatch(batchId, principal);
            return toResponse(batch, itemRepository.findByBatchIdWithApplication(batchId));
        });
    }

    private void submit(ItemTask task) {
        try {
            executor.execute(() -> process(task));
        } catch (TaskRejectedException e) {
            log.warn("Batch dosyası {} kuyruk dolu olduğu için işlenemedi", task.itemId());
            batchProgressTracker.record(task.itemId(), BatchItemStatus.FAILED, AsyncAnalysisService.BUSY_MESSAGE,
                    BatchProgressTracker.Outcome.FAILED);
        }
    }

    /** Tek bir dosyayı işler (arka plan iş parçacığında). Hata dışarı fırlatılmaz. */
    void process(ItemTask task) {
        try {
            PdfService.ExtractedPdf pdf;
            try {
                pdf = pdfService.extract(task.upload().bytes());
            } catch (ApiException e) {
                // PDF değil / şifreli / taranmış: başvuru oluşmaz, nedeni dosya kaydında kalır
                batchProgressTracker.record(task.itemId(), BatchItemStatus.FAILED, e.getMessage(), BatchProgressTracker.Outcome.FAILED);
                return;
            }
            if (applicationRepository.existsByJobIdAndCvHash(task.jobId(), pdf.sha256())) {
                batchProgressTracker.record(task.itemId(), BatchItemStatus.DUPLICATE, DUPLICATE_MESSAGE, BatchProgressTracker.Outcome.DUPLICATE);
                return;
            }
            Long applicationId = createApplication(task, pdf);
            if (applicationId == null) {
                // Aynı PDF aynı batch'te iki kez vardı ve diğeri az önce kaydedildi (unique index yakaladı)
                batchProgressTracker.record(task.itemId(), BatchItemStatus.DUPLICATE, DUPLICATE_MESSAGE, BatchProgressTracker.Outcome.DUPLICATE);
                return;
            }
            // Bu iş parçacığında devam edilir: dosya başına tek iş, ayrıca kuyruğa girmez
            asyncAnalysisService.analyze(applicationId);
        } catch (RuntimeException e) {
            log.error("Batch dosyası {} işlenemedi", task.itemId(), e);
            batchProgressTracker.record(task.itemId(), BatchItemStatus.FAILED, AsyncAnalysisService.UNEXPECTED_MESSAGE,
                    BatchProgressTracker.Outcome.FAILED);
        }
    }

    /**
     * Dosyayı saklar ve {@code RECRUITER_UPLOAD} başvurusunu oluşturur. Dosya kaydı PENDING kalır;
     * analiz bitince sonuçlandırılır.
     *
     * @return başvuru id'si; aynı PDF eşzamanlı olarak kaydedildiyse null
     */
    private Long createApplication(ItemTask task, PdfService.ExtractedPdf pdf) {
        String fileKey = fileStorageService.store(pdf.bytes());
        try {
            return transactionTemplate.execute(status -> {
                AfterCommit.onRollback(() -> fileStorageService.delete(fileKey));
                BatchUploadItem item = itemRepository.findById(task.itemId()).orElseThrow();
                Application app = new Application();
                app.setJob(jobPostingRepository.getReferenceById(task.jobId()));
                app.setBatch(item.getBatch());
                app.setSource(ApplicationSource.RECRUITER_UPLOAD);
                // Geçici ad: analiz CV'den adı çıkarınca değiştirilir
                app.setCandidateFullName(displayName(task.upload().fileName()));
                app.setCandidateEmail(PiiMaskingService.findFirstEmail(pdf.text())
                        .filter(email -> email.length() <= 150).orElse(null));
                app.setCvFileKey(fileKey);
                app.setCvHash(pdf.sha256());
                app.setCvRawText(pdf.text());
                app.setTalentPoolConsent(false); // İK yüklemeleri havuza asla girmez
                applicationRepository.saveAndFlush(app);
                item.setApplication(app);
                cacheService.evictAfterCommit(CacheConfig.JOB_STATS, task.jobId());
                return app.getId();
            });
        } catch (DataIntegrityViolationException e) {
            // Yalnızca gerçekten aynı PDF eşzamanlı kaydedildiyse tekrar sayılır; başka bir kısıt ihlali
            // (ör. alan uzunluğu) dosyayı FAILED yapmalı, "tekrar" diye gizlenmemeli.
            if (applicationRepository.existsByJobIdAndCvHash(task.jobId(), pdf.sha256())) {
                return null;
            }
            throw e;
        }
    }

    private BatchUploadResponse toResponse(BatchUpload batch, List<BatchUploadItem> items) {
        return new BatchUploadResponse(batch.getId(), batch.getJob().getId(), batch.getTotalFiles(),
                batch.getCompletedCount(), batch.getFailedCount(), batch.getDuplicateCount(), batch.getStatus(),
                batch.getCreatedAt(), batch.getFinishedAt(), items.stream().map(applicationMapper::toBatchItem).toList());
    }

    private static List<Upload> readAll(List<MultipartFile> files) {
        List<Upload> uploads = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            try {
                uploads.add(new Upload(safeFileName(file.getOriginalFilename(), i + 1), file.getBytes()));
            } catch (IOException e) {
                throw new BadRequestException("Yüklenen dosyalardan biri okunamadı.");
            }
        }
        return uploads;
    }

    /**
     * İstemcinin gönderdiği adı yalnızca gösterim için temizler: yol kısmı ("C:\\x\\cv.pdf", "../cv.pdf")
     * ve kontrol karakterleri atılır, uzunluk sınırlanır. Diskte dosya adı olarak asla kullanılmaz.
     */
    static String safeFileName(String original, int index) {
        String name = original == null ? "" : original;
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);
        name = name.replaceAll("\\p{Cntrl}", "").strip();
        if (name.isEmpty()) {
            name = "dosya-" + index + ".pdf";
        }
        return name.length() > BatchUploadItem.FILE_NAME_MAX_LENGTH ? name.substring(0, BatchUploadItem.FILE_NAME_MAX_LENGTH) : name;
    }

    /** Dosya adından geçici aday adı: uzantı atılır, alt çizgi/tire boşluğa çevrilir ("ayse_yilmaz.pdf" → "ayse yilmaz"). */
    static String displayName(String fileName) {
        String base = fileName.toLowerCase(Locale.ROOT).endsWith(".pdf") ? fileName.substring(0, fileName.length() - 4) : fileName;
        String name = base.replace('_', ' ').replace('-', ' ').strip();
        if (name.isEmpty()) {
            name = fileName;
        }
        return name.length() > 100 ? name.substring(0, 100) : name;
    }

    /** Okunmuş dosya: ad (gösterim için) ve içerik. */
    record Upload(String fileName, byte[] bytes) {
    }

    /** Arka plan işine taşınan veri (entity değil). */
    record ItemTask(Long itemId, Long jobId, Long recruiterId, Upload upload) {
    }
}
