package com.example.aihire.service;

import com.example.aihire.config.CacheConfig;
import com.example.aihire.dto.request.ApplicationSearchCriteria;
import com.example.aihire.dto.response.CvCheckAiResult;
import com.example.aihire.dto.response.CvCheckReport;
import com.example.aihire.dto.response.ApplicationDetailResponse;
import com.example.aihire.dto.response.ApplicationResponse;
import com.example.aihire.dto.response.CandidateComparisonDto;
import com.example.aihire.dto.response.PageResponse;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.exception.AccessDeniedBusinessException;
import com.example.aihire.exception.BadRequestException;
import com.example.aihire.exception.BusinessRuleException;
import com.example.aihire.exception.DuplicateResourceException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.mapper.ApplicationMapper;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.JobPostingRepository;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.security.OwnershipGuard;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.specification.ApplicationSpecification;
import com.example.aihire.util.SortWhitelist;
import com.example.aihire.statemachine.ApplicationStatusTransitions;
import com.example.aihire.statemachine.TransitionActor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

/**
 * Başvuru işlemleri (Bölüm 8, Başvurular).
 * <ul>
 *   <li>Yetki: rol + sahiplik ({@link OwnershipGuard}); ihlalde 404.</li>
 *   <li>Durum değişiklikleri yalnızca {@link ApplicationStatusTransitions#validate} sonrasında yapılır.</li>
 *   <li>PDF işleme ve dosya saklama transaction dışında; veritabanı yazımı kısa transaction'da.
 *       Transaction geri alınırsa saklanan dosya silinir.</li>
 *   <li>Analiz commit sonrasında arka planda başlar; istemci {@code 202 Accepted} alır.</li>
 * </ul>
 */
@Service
public class ApplicationService {

    /** Karşılaştırma matrisine giren durumlar (Bölüm 8). */
    private static final EnumSet<ApplicationStatus> COMPARABLE = EnumSet.of(ApplicationStatus.ANALYZED, ApplicationStatus.SHORTLISTED);

    private final ApplicationRepository applicationRepository;
    private final JobPostingRepository jobPostingRepository;
    private final UserRepository userRepository;
    private final OwnershipGuard ownershipGuard;
    private final PdfService pdfService;
    private final PiiMaskingService piiMaskingService;
    private final GeminiService geminiService;
    private final AtsInspector atsInspector;
    private final FileStorageService fileStorageService;
    private final AsyncAnalysisService asyncAnalysisService;
    private final CacheService cacheService;
    private final ApplicationMapper mapper;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public ApplicationService(ApplicationRepository applicationRepository, JobPostingRepository jobPostingRepository,
                              UserRepository userRepository, OwnershipGuard ownershipGuard, PdfService pdfService,
                              PiiMaskingService piiMaskingService, GeminiService geminiService,
                              AtsInspector atsInspector,
                              FileStorageService fileStorageService, AsyncAnalysisService asyncAnalysisService,
                              CacheService cacheService, ApplicationMapper mapper,
                              TransactionTemplate transactionTemplate, Clock clock) {
        this.applicationRepository = applicationRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.userRepository = userRepository;
        this.ownershipGuard = ownershipGuard;
        this.pdfService = pdfService;
        this.piiMaskingService = piiMaskingService;
        this.geminiService = geminiService;
        this.atsInspector = atsInspector;
        this.fileStorageService = fileStorageService;
        this.asyncAnalysisService = asyncAnalysisService;
        this.cacheService = cacheService;
        this.mapper = mapper;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    // =====================================================================
    // Aday işlemleri
    // =====================================================================

    /**
     * Adayın PDF CV ile başvurusu. PDF hataları (415/422) hemen döner; analiz arka planda yapılır.
     *
     * @throws DuplicateResourceException aday bu ilana zaten başvurduysa veya aynı PDF bu ilana yüklenmişse (409)
     * @throws BusinessRuleException      ilan kapalıysa (422)
     */
    public ApplicationResponse apply(UserPrincipal principal, Long jobId, MultipartFile file) {
        requireCandidate(principal);
        PdfService.ExtractedPdf pdf = pdfService.extract(file);
        String fileKey = fileStorageService.store(pdf.bytes());
        try {
            return transactionTemplate.execute(status -> {
                AfterCommit.onRollback(() -> fileStorageService.delete(fileKey));
                JobPosting job = jobPostingRepository.findById(jobId).orElseThrow(() -> ResourceNotFoundException.of("İlan", jobId));
                if (!job.isActive()) {
                    throw new BusinessRuleException("Bu ilan başvuruya kapalı.");
                }
                if (applicationRepository.existsByCandidateIdAndJobId(principal.id(), jobId)) {
                    throw new DuplicateResourceException("Bu ilana zaten başvurdunuz.");
                }
                if (applicationRepository.existsByJobIdAndCvHash(jobId, pdf.sha256())) {
                    throw new DuplicateResourceException("Bu CV bu ilana daha önce yüklenmiş.");
                }
                User candidate = userRepository.findById(principal.id())
                        .orElseThrow(() -> ResourceNotFoundException.of("Kullanıcı", principal.id()));
                Application app = new Application();
                app.setJob(job);
                app.setCandidate(candidate);
                app.setSource(ApplicationSource.SELF_APPLIED);
                app.setCandidateFullName(candidate.getFullName());
                app.setCandidateEmail(candidate.getEmail());
                app.setCvFileKey(fileKey);
                app.setCvHash(pdf.sha256());
                app.setCvRawText(pdf.text());
                app.setTalentPoolConsent(candidate.isTalentPoolConsent());
                applicationRepository.saveAndFlush(app);
                cacheService.evictAfterCommit(CacheConfig.JOB_STATS, jobId);
                asyncAnalysisService.submitAfterCommit(app.getId());
                return mapper.toResponse(app);
            });
        } catch (DataIntegrityViolationException e) {
            // Kontrollerden sonra eşzamanlı gelen aynı başvuru (unique index yakaladı)
            throw new DuplicateResourceException("Bu ilana zaten başvurdunuz veya bu CV daha önce yüklenmiş.");
        }
    }

    /**
     * Adayın başvurmadan önce PDF CV'sini bir ilana (kayıtlı ilan ya da yapıştırılan metin) göre kontrol ettirmesi:
     * Gemini içerik değerlendirmesi + sunucuda hesaplanan ATS raporu. Hiçbir şey kaydedilmez
     * (yalnızca {@code ai_call_logs} yazılır); ilan transaction'ı Gemini çağrısından önce kapanır.
     *
     * @param jobId   kayıtlı ilanın id'si (jobText ile birlikte verilemez)
     * @param jobText yapıştırılan ilan metni (jobId ile birlikte verilemez)
     * @throws BadRequestException       ikisi birden ya da hiçbiri verilirse (400)
     * @throws ResourceNotFoundException ilan yoksa (404)
     * @throws BusinessRuleException     ilan kapalıysa (422)
     */
    public CvCheckReport cvCheck(UserPrincipal principal, Long jobId, String jobText, MultipartFile file) {
        requireCandidate(principal);
        boolean hasText = jobText != null && !jobText.isBlank();
        if ((jobId != null) == hasText) {
            throw new BadRequestException("İlan seçin ya da ilan metnini yapıştırın (ikisi birden olmaz).");
        }
        JobContext job;
        if (jobId != null) {
            // open-in-view kapalı: lazy alanlar transaction içinde JobContext'e kopyalanır
            job = transactionTemplate.execute(status -> {
                JobPosting posting = jobPostingRepository.findById(jobId)
                        .orElseThrow(() -> ResourceNotFoundException.of("İlan", jobId));
                if (!posting.isActive()) {
                    throw new BusinessRuleException("Bu ilan başvuruya kapalı.");
                }
                return JobContext.from(posting);
            });
        } else {
            job = JobContext.fromText(jobText.strip());
        }

        PdfService.ExtractedPdf pdf = pdfService.extract(file);
        String maskedCv = piiMaskingService.mask(pdf.text());
        CvCheckAiResult ai = geminiService.cvCheck(maskedCv, job);

        // Modelin uydurduğu 'before' alıntısı (CV'de geçmeyen) boşaltılır; öneri kalır
        String foldedCv = normalizeForQuote(maskedCv);
        List<CvCheckAiResult.Improvement> improvements = ai.improvements().stream()
                .map(i -> i.before() == null || i.before().isBlank() || foldedCv.contains(normalizeForQuote(i.before()))
                        ? i
                        : new CvCheckAiResult.Improvement(i.priority(), i.title(), i.detail(), "", i.after()))
                .toList();
        // Aynı denetim şart kanıtına da uygulanır (doğrulamadan sonra): CV'de geçmeyen kanıt boşaltılır, istemciler
        // kanıt yerine notu ya da "CV'de karşılığı yok." yazar
        List<CvCheckAiResult.RequirementCheck> requirements = ai.requirements().stream()
                .map(r -> r.evidence() == null || r.evidence().isBlank()
                        || foldedCv.contains(normalizeForQuote(r.evidence()))
                        ? r
                        : new CvCheckAiResult.RequirementCheck(r.requirement(), r.importance(), r.status(), "", r.note()))
                .toList();

        // ATS CV'yi ham haliyle görür: anahtar kelimeler maskesiz metinde aranır
        List<CvCheckReport.AtsCheck> checks = atsInspector.inspect(pdf);
        List<CvCheckReport.KeywordMatch> keywords = atsInspector.matchKeywords(pdf.text(), ai.keywords());
        int coverage = AtsInspector.keywordCoverage(keywords);
        CvCheckReport.Ats ats = new CvCheckReport.Ats(AtsInspector.atsScore(coverage, checks), coverage, keywords,
                checks, ai.contentIssues());
        return new CvCheckReport(ai.verdict(), ai.summary(), ai.matchScore(), ai.scoreBreakdown(), requirements,
                improvements, ai.interviewQuestions(), ats);
    }

    /** Alıntı karşılaştırması için harf büyüklüğü ve boşluk farklarını giderir. */
    private static String normalizeForQuote(String text) {
        return AiResponseValidator.foldCase(text).replaceAll("\\s+", " ");
    }

    /** Adayın kendi başvuruları. */
    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> myApplications(UserPrincipal principal, Pageable pageable) {
        requireCandidate(principal);
        return PageResponse.from(applicationRepository.findByCandidateId(principal.id(),
                SortWhitelist.apply(pageable, SortWhitelist.APPLICATION_FIELDS, SortWhitelist.APPLICATION_DEFAULT)), mapper::toResponse);
    }

    /** Başvuruyu geri çeker (yalnızca başvuru sahibi aday; karar verilmemiş başvurular). */
    @Transactional
    public ApplicationResponse withdraw(Long applicationId, UserPrincipal principal) {
        Application app = ownershipGuard.requireCandidateOwnedApplication(applicationId, principal);
        changeStatus(app, ApplicationStatus.WITHDRAWN, TransitionActor.CANDIDATE);
        return mapper.toResponse(app);
    }

    // =====================================================================
    // Ortak (sahiplik kurallarına göre)
    // =====================================================================

    /** Başvuru detayı: aday kendi başvurusunu, İK kendi ilanına yapılanı görür. */
    @Transactional(readOnly = true)
    public ApplicationDetailResponse getDetail(Long applicationId, UserPrincipal principal) {
        return mapper.toDetail(ownershipGuard.requireApplicationAccess(applicationId, principal));
    }

    /** Orijinal PDF (sahiplik kurallarına göre). */
    public CvFile downloadCv(Long applicationId, UserPrincipal principal) {
        Application app = transactionTemplate.execute(status -> ownershipGuard.requireApplicationAccess(applicationId, principal));
        return new CvFile("cv-" + applicationId + ".pdf", fileStorageService.load(app.getCvFileKey()));
    }

    /**
     * FAILED başvuruyu yeniden analize gönderir (aday: kendi başvurusu, İK: kendi ilanındaki başvuru).
     *
     * @throws BusinessRuleException deneme hakkı dolduysa (en fazla 3, 422)
     */
    @Transactional
    public ApplicationResponse reanalyze(Long applicationId, UserPrincipal principal) {
        Application app;
        TransitionActor actor;
        if (principal.isCandidate()) {
            app = ownershipGuard.requireCandidateOwnedApplication(applicationId, principal);
            actor = TransitionActor.CANDIDATE;
        } else {
            app = ownershipGuard.requireRecruiterOwnedApplication(applicationId, principal);
            actor = TransitionActor.RECRUITER;
        }
        ApplicationStatusTransitions.validate(app.getStatus(), ApplicationStatus.PROCESSING, actor);
        if (!ApplicationStatusTransitions.canRetryAnalysis(app.getAnalysisAttempts())) {
            throw new BusinessRuleException("Bu başvuru için yeniden analiz hakkı doldu (en fazla "
                    + ApplicationStatusTransitions.MAX_ANALYSIS_ATTEMPTS + " deneme).");
        }
        app.setStatus(ApplicationStatus.PROCESSING);
        app.setErrorMessage(null);
        applicationRepository.flush();
        cacheService.evictAfterCommit(CacheConfig.JOB_STATS, app.getJob().getId());
        asyncAnalysisService.submitAfterCommit(app.getId());
        return mapper.toResponse(app);
    }

    // =====================================================================
    // İK işlemleri
    // =====================================================================

    /** İK'nın kendi ilanlarındaki başvurular (filtre + sayfalama). */
    @Transactional(readOnly = true)
    public PageResponse<ApplicationResponse> search(UserPrincipal principal, ApplicationSearchCriteria criteria, Pageable pageable) {
        requireRecruiter(principal);
        return PageResponse.from(applicationRepository.findAll(
                ApplicationSpecification.forRecruiter(principal.id(), criteria),
                SortWhitelist.apply(pageable, SortWhitelist.APPLICATION_FIELDS, SortWhitelist.APPLICATION_DEFAULT)), mapper::toResponse);
    }

    /** Karşılaştırma matrisi: ilandaki ANALYZED / SHORTLISTED adaylar, skora göre. */
    @Transactional(readOnly = true)
    public List<CandidateComparisonDto> compare(Long jobId, UserPrincipal principal) {
        ownershipGuard.requireOwnedJob(jobId, principal);
        return applicationRepository.findForComparison(jobId, COMPARABLE).stream().map(mapper::toComparison).toList();
    }

    /** İK kararı: SHORTLISTED veya REJECTED (yalnızca ANALYZED başvurular ve karar düzeltme). */
    @Transactional
    public ApplicationResponse updateStatus(Long applicationId, UserPrincipal principal, ApplicationStatus newStatus) {
        Application app = ownershipGuard.requireRecruiterOwnedApplication(applicationId, principal);
        // Karar zamanı durumla aynı flush'ta yazılır (tek UPDATE, sürüm bir kez artar)
        changeStatus(app, newStatus, TransitionActor.RECRUITER, a -> a.setDecidedAt(clock.instant()));
        return mapper.toResponse(app);
    }

    // =====================================================================
    // Yardımcılar
    // =====================================================================

    private void changeStatus(Application app, ApplicationStatus target, TransitionActor actor) {
        changeStatus(app, target, actor, a -> { });
    }

    /** Durumu doğrulayıp değiştirir; {@code extra} geçiş doğrulandıktan sonra, aynı flush'tan önce uygulanır. */
    private void changeStatus(Application app, ApplicationStatus target, TransitionActor actor, Consumer<Application> extra) {
        ApplicationStatusTransitions.validate(app.getStatus(), target, actor);
        app.setStatus(target);
        extra.accept(app);
        // flush: optimistic lock çakışması (örn. analiz aynı anda bitti) bu istekte 409 olarak dönsün
        applicationRepository.flush();
        cacheService.evictAfterCommit(CacheConfig.JOB_STATS, app.getJob().getId());
    }

    private static void requireCandidate(UserPrincipal principal) {
        if (principal == null || !principal.isCandidate()) {
            throw new AccessDeniedBusinessException("Bu işlem yalnızca aday hesapları içindir.");
        }
    }

    private static void requireRecruiter(UserPrincipal principal) {
        if (principal == null || !principal.isRecruiter()) {
            throw new AccessDeniedBusinessException("Bu işlem yalnızca İK hesapları içindir.");
        }
    }

    /** İndirilecek PDF: güvenli dosya adı (istemcinin verdiği ad kullanılmaz) ve içerik. */
    public record CvFile(String fileName, byte[] content) {
    }
}
