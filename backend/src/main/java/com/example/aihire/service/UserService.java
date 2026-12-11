package com.example.aihire.service;

import com.example.aihire.config.CacheConfig;
import com.example.aihire.dto.response.RecommendedJobResponse;
import com.example.aihire.dto.response.UserResponse;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.exception.AccessDeniedBusinessException;
import com.example.aihire.exception.BusinessRuleException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.mapper.JobPostingMapper;
import com.example.aihire.mapper.UserMapper;
import com.example.aihire.repository.JobPostingRepository;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.repository.projection.JobSimilarity;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.util.VectorUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Profil işlemleri: profil bilgisi, profil CV'si ve semantik ilan önerileri (Bölüm 8, Kimlik & Profil).
 * <p>
 * Profil CV'si yüklenirken AI çağrısı (embedding) transaction DIŞINDA yapılır: yavaş bir dış çağrı süresince
 * veritabanı bağlantısı tutulmaz. Veritabanı yalnızca sonuç yazılırken kısa bir transaction'da kullanılır.
 */
@Service
public class UserService {

    /** Önerilen ilan sayısı (Senaryo 2: "en uygun ilk 5 ilan"). */
    static final int RECOMMENDATION_LIMIT = 5;

    private final UserRepository userRepository;
    private final JobPostingRepository jobPostingRepository;
    private final PdfService pdfService;
    private final PiiMaskingService piiMaskingService;
    private final EmbeddingService embeddingService;
    private final FileStorageService fileStorageService;
    private final CacheService cacheService;
    private final UserMapper userMapper;
    private final JobPostingMapper jobPostingMapper;
    private final TransactionTemplate transactionTemplate;

    public UserService(UserRepository userRepository, JobPostingRepository jobPostingRepository,
                       PdfService pdfService, PiiMaskingService piiMaskingService, EmbeddingService embeddingService,
                       FileStorageService fileStorageService, CacheService cacheService, UserMapper userMapper,
                       JobPostingMapper jobPostingMapper, TransactionTemplate transactionTemplate) {
        this.userRepository = userRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.pdfService = pdfService;
        this.piiMaskingService = piiMaskingService;
        this.embeddingService = embeddingService;
        this.fileStorageService = fileStorageService;
        this.cacheService = cacheService;
        this.userMapper = userMapper;
        this.jobPostingMapper = jobPostingMapper;
        this.transactionTemplate = transactionTemplate;
    }

    /** Oturumdaki kullanıcının profili. */
    public UserResponse getProfile(Long userId) {
        return userMapper.toResponse(loadUser(userId));
    }

    /**
     * Profil CV'sini yükler: PDF doğrulanır, metin çıkarılır, maskelenmiş metinden vektör üretilir.
     * <p>
     * Vektör {@code RETRIEVAL_QUERY} tipinde üretilir, çünkü profil vektörünün tek kullanımı ilanlar
     * (belge vektörleri) arasında arama yapmaktır; yani sorgu tarafıdır (Bölüm 6.1).
     * Eski PDF yalnızca yeni kayıt commit edildikten sonra silinir; yazma başarısız olursa yeni dosya silinir.
     */
    public UserResponse uploadProfileCv(UserPrincipal principal, MultipartFile file) {
        if (!principal.isCandidate()) {
            throw new AccessDeniedBusinessException("Profil CV'si yalnızca adaylar için yüklenebilir.");
        }
        PdfService.ExtractedPdf pdf = pdfService.extract(file);
        float[] embedding = embeddingService.embedQuery(piiMaskingService.mask(pdf.text()));
        String newKey = fileStorageService.store(pdf.bytes());

        User saved = transactionTemplate.execute(status -> {
            AfterCommit.onRollback(() -> fileStorageService.delete(newKey));
            User user = loadUser(principal.id());
            String oldKey = user.getProfileCvFileKey();
            user.setProfileCvText(pdf.text());
            user.setProfileCvFileKey(newKey);
            user.setProfileEmbedding(embedding);
            if (oldKey != null) {
                AfterCommit.run(() -> fileStorageService.delete(oldKey));
            }
            // Öneriler profil vektörüne bağlı; eskisi 5 dk boyunca görünmesin
            cacheService.evictAfterCommit(CacheConfig.RECOMMENDED_JOBS, user.getId());
            return user;
        });
        return userMapper.toResponse(saved);
    }

    /**
     * Profil vektörüne en yakın 5 aktif ilan (kullanıcı bazında 5 dk cache).
     *
     * @throws BusinessRuleException profil CV'si yoksa (422)
     */
    public List<RecommendedJobResponse> recommendedJobs(Long userId) {
        return cacheService.getOrLoad(CacheConfig.RECOMMENDED_JOBS, userId, () -> loadRecommendations(userId));
    }

    private List<RecommendedJobResponse> loadRecommendations(Long userId) {
        User user = loadUser(userId);
        if (user.getProfileEmbedding() == null) {
            throw new BusinessRuleException("İlan önerilerini görmek için önce profil CV'nizi yükleyin.");
        }
        List<JobSimilarity> matches = jobPostingRepository.findMostSimilarActiveJobs(
                VectorUtils.toPgVector(user.getProfileEmbedding()), RECOMMENDATION_LIMIT);
        Map<Long, JobPosting> jobs = jobPostingRepository.findAllById(matches.stream().map(JobSimilarity::getJobId).toList())
                .stream().collect(Collectors.toMap(JobPosting::getId, Function.identity()));
        // findAllById sırayı korumaz; benzerlik sırası sorgudan gelir
        return matches.stream()
                .filter(m -> jobs.containsKey(m.getJobId()))
                .map(m -> new RecommendedJobResponse(jobPostingMapper.toResponse(jobs.get(m.getJobId())), m.getSimilarity()))
                .toList();
    }

    private User loadUser(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> ResourceNotFoundException.of("Kullanıcı", userId));
    }
}
