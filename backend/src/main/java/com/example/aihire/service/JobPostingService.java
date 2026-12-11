package com.example.aihire.service;

import com.example.aihire.config.CacheConfig;
import com.example.aihire.dto.request.CreateJobRequest;
import com.example.aihire.dto.request.JobSearchCriteria;
import com.example.aihire.dto.request.UpdateJobRequest;
import com.example.aihire.dto.response.JobPostingResponse;
import com.example.aihire.dto.response.JobStatsResponse;
import com.example.aihire.dto.response.PageResponse;
import com.example.aihire.dto.response.RecruiterJobResponse;
import com.example.aihire.dto.response.TalentPoolCandidateDto;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.exception.AccessDeniedBusinessException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.mapper.JobPostingMapper;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.JobPostingRepository;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.repository.projection.StatusCount;
import com.example.aihire.repository.projection.TalentPoolMatch;
import com.example.aihire.security.OwnershipGuard;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.specification.JobPostingSpecification;
import com.example.aihire.util.SortWhitelist;
import com.example.aihire.util.VectorUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * İlan yönetimi, ilan listesi/detayı, istatistikler ve yetenek havuzu araması (Bölüm 8, İş İlanları).
 * <p>
 * Yetki: oluşturma/güncelleme/kapatma, istatistik ve havuz araması yalnızca ilanın sahibi İK içindir
 * ({@link OwnershipGuard}; ihlalde 404). Kapalı ilanın detayını yalnızca sahibi görebilir.
 * Cache: {@code jobDetails} ve {@code jobStats} DTO olarak tutulur; değişiklikte commit sonrası temizlenir.
 */
@Service
public class JobPostingService {

    /** Yetenek havuzu araması için varsayılan ve en fazla aday sayısı. */
    public static final int DEFAULT_MATCH_LIMIT = 20;
    public static final int MAX_MATCH_LIMIT = 50;

    /** Skor dağılımı aralıkları (istatistik ekranındaki histogram). */
    private static final int[][] SCORE_BUCKETS = {{0, 24}, {25, 49}, {50, 74}, {75, 100}};

    private final JobPostingRepository jobPostingRepository;
    private final ApplicationRepository applicationRepository;
    private final UserRepository userRepository;
    private final OwnershipGuard ownershipGuard;
    private final JobEmbeddingService jobEmbeddingService;
    private final EmbeddingService embeddingService;
    private final CacheService cacheService;
    private final JobPostingMapper mapper;
    private final Clock clock;

    public JobPostingService(JobPostingRepository jobPostingRepository, ApplicationRepository applicationRepository,
                             UserRepository userRepository, OwnershipGuard ownershipGuard,
                             JobEmbeddingService jobEmbeddingService, EmbeddingService embeddingService,
                             CacheService cacheService, JobPostingMapper mapper, Clock clock) {
        this.jobPostingRepository = jobPostingRepository;
        this.applicationRepository = applicationRepository;
        this.userRepository = userRepository;
        this.ownershipGuard = ownershipGuard;
        this.jobEmbeddingService = jobEmbeddingService;
        this.embeddingService = embeddingService;
        this.cacheService = cacheService;
        this.mapper = mapper;
        this.clock = clock;
    }

    // =====================================================================
    // Yazma işlemleri (İK)
    // =====================================================================

    /** Yeni ilan; embedding commit sonrası arka planda üretilir. */
    @Transactional
    public JobPostingResponse create(UserPrincipal principal, CreateJobRequest request) {
        requireRecruiter(principal);
        User recruiter = userRepository.getReferenceById(principal.id());
        JobPosting job = jobPostingRepository.saveAndFlush(mapper.toEntity(request, recruiter));
        jobEmbeddingService.refreshAfterCommit(job.getId());
        return mapper.toResponse(job);
    }

    /**
     * İlanı günceller. Eski vektör artık metni temsil etmediği için silinir ve yeniden üretilir
     * (bu kısa sürede ilan önerilerde görünmez; yanlış öneri yapmaktan iyidir).
     */
    @Transactional
    public JobPostingResponse update(Long jobId, UserPrincipal principal, UpdateJobRequest request) {
        JobPosting job = ownershipGuard.requireOwnedJob(jobId, principal);
        mapper.updateEntity(job, request);
        job.setEmbedding(null);
        jobPostingRepository.flush();
        cacheService.evictJob(jobId);
        jobEmbeddingService.refreshAfterCommit(jobId);
        return mapper.toResponse(job);
    }

    /** İlanı kapatır ({@code active=false}) veya yeniden açar. Kapalı ilana başvuru yapılamaz. */
    @Transactional
    public JobPostingResponse updateStatus(Long jobId, UserPrincipal principal, boolean active) {
        JobPosting job = ownershipGuard.requireOwnedJob(jobId, principal);
        if (job.isActive() != active) {
            job.setActive(active);
            job.setClosedAt(active ? null : clock.instant());
            jobPostingRepository.flush();
            cacheService.evictJob(jobId);
        }
        return mapper.toResponse(job);
    }

    // =====================================================================
    // Okuma işlemleri
    // =====================================================================

    /** Herkese açık, filtrelenebilir aktif ilan listesi. */
    @Transactional(readOnly = true)
    public PageResponse<JobPostingResponse> search(JobSearchCriteria criteria, Pageable pageable) {
        return PageResponse.from(jobPostingRepository.findAll(JobPostingSpecification.publicSearch(criteria),
                        SortWhitelist.apply(pageable, SortWhitelist.JOB_FIELDS, SortWhitelist.JOB_DEFAULT)),
                mapper::toResponse);
    }

    /** İK'nın kendi ilanları (aktif + kapalı), başvuru sayılarıyla. */
    @Transactional(readOnly = true)
    public PageResponse<RecruiterJobResponse> myJobs(UserPrincipal principal, Pageable pageable) {
        requireRecruiter(principal);
        Page<JobPosting> page = jobPostingRepository.findByRecruiterId(principal.id(),
                SortWhitelist.apply(pageable, SortWhitelist.JOB_FIELDS, SortWhitelist.JOB_DEFAULT));
        List<Long> ids = page.getContent().stream().map(JobPosting::getId).toList();
        // Tek sorguda tüm sayfanın sayıları (ilan başına ayrı COUNT yerine)
        Map<Long, Long> counts = ids.isEmpty() ? Map.of() : applicationRepository.countByJobIds(ids).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        return PageResponse.from(page, job -> new RecruiterJobResponse(mapper.toResponse(job), counts.getOrDefault(job.getId(), 0L)));
    }

    /**
     * İlan detayı (10 dk cache). Kapalı ilan yalnızca sahibine gösterilir; diğerleri için 404.
     *
     * @param principal oturum açılmamışsa {@code null}
     */
    public JobPostingResponse getJob(Long jobId, UserPrincipal principal) {
        JobPostingResponse job = cacheService.getOrLoad(CacheConfig.JOB_DETAILS, jobId, () ->
                jobPostingRepository.findWithRecruiterById(jobId)
                        .map(mapper::toResponse)
                        .orElseThrow(() -> ResourceNotFoundException.of("İlan", jobId)));
        // Kontrol cache'ten SONRA yapılır: cache'teki DTO herkes için aynıdır, görünürlük isteğe göre değişir
        boolean owner = principal != null && principal.isRecruiter() && Objects.equals(job.recruiterId(), principal.id());
        if (!job.active() && !owner) {
            throw ResourceNotFoundException.of("İlan", jobId);
        }
        return job;
    }

    /** İlan istatistikleri (2 dk cache): durum dağılımı, ortalama skor, skor histogramı. */
    public JobStatsResponse stats(Long jobId, UserPrincipal principal) {
        ownershipGuard.requireOwnedJob(jobId, principal);
        return cacheService.getOrLoad(CacheConfig.JOB_STATS, jobId, () -> loadStats(jobId));
    }

    private JobStatsResponse loadStats(Long jobId) {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            counts.put(status, 0L); // istemci her durumu (0 olsa da) görsün
        }
        for (StatusCount row : applicationRepository.countByStatusForJob(jobId)) {
            counts.put(row.getStatus(), row.getCount());
        }
        long total = counts.values().stream().mapToLong(Long::longValue).sum();

        Map<String, Long> distribution = new LinkedHashMap<>();
        List<Integer> scores = applicationRepository.findScoresForJob(jobId);
        for (int[] bucket : SCORE_BUCKETS) {
            distribution.put(bucket[0] + "-" + bucket[1],
                    scores.stream().filter(s -> s >= bucket[0] && s <= bucket[1]).count());
        }
        Double average = applicationRepository.averageScoreForJob(jobId);
        // Ortalamayı tek ondalığa yuvarla (ekranda 73.4 gibi gösterilir)
        Double rounded = average == null ? null : Math.round(average * 10) / 10.0;
        return new JobStatsResponse(jobId, total, Collections.unmodifiableMap(counts), rounded,
                Collections.unmodifiableMap(distribution));
    }

    /**
     * Yetenek havuzu: ilana en yakın, havuz rızası vermiş adaylar (Senaryo 1.4).
     * İlan metni {@code RETRIEVAL_QUERY} tipinde vektörleştirilir; burada ilan arama sorgusu rolündedir (Bölüm 6.1).
     * AI çağrısı transaction dışında yapılır.
     */
    public List<TalentPoolCandidateDto> matchingCandidates(Long jobId, UserPrincipal principal, Integer limit) {
        JobPosting job = ownershipGuard.requireOwnedJob(jobId, principal);
        int effectiveLimit = limit == null ? DEFAULT_MATCH_LIMIT : Math.clamp(limit, 1, MAX_MATCH_LIMIT);
        float[] query = embeddingService.embedQuery(EmbeddingService.jobText(JobContext.from(job)));

        List<TalentPoolMatch> matches = applicationRepository.findTalentPoolMatches(
                VectorUtils.toPgVector(query), jobId, effectiveLimit);
        Map<Long, User> users = userRepository.findAllById(matches.stream().map(TalentPoolMatch::getCandidateId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return matches.stream()
                .filter(m -> users.containsKey(m.getCandidateId()))
                .map(m -> {
                    User user = users.get(m.getCandidateId());
                    return new TalentPoolCandidateDto(user.getId(), m.getApplicationId(), user.getFullName(),
                            user.getTitle(), m.getSimilarity());
                })
                .toList();
    }

    private static void requireRecruiter(UserPrincipal principal) {
        if (principal == null || !principal.isRecruiter()) {
            throw new AccessDeniedBusinessException("Bu işlem yalnızca İK hesapları içindir.");
        }
    }
}
