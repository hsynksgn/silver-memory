package com.example.aihire.service;

import com.example.aihire.config.CacheConfig;
import com.example.aihire.dto.request.UpdateConsentsRequest;
import com.example.aihire.dto.response.UserDataExportResponse;
import com.example.aihire.dto.response.UserResponse;
import com.example.aihire.entity.User;
import com.example.aihire.exception.AccessDeniedBusinessException;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.mapper.ApplicationMapper;
import com.example.aihire.mapper.InterviewMapper;
import com.example.aihire.mapper.UserMapper;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.InterviewSessionRepository;
import com.example.aihire.repository.JobPostingRepository;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.security.UserPrincipal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * KVKK veri hakları (Bölüm 6.11): yetenek havuzu rızası, veri dışa aktarma ve hesap silme.
 * <p>
 * Okul projesi kararıyla saklama süresi işi ({@code DataRetentionService}) yoktur.
 */
@Service
public class ConsentService {

    private static final Logger log = LoggerFactory.getLogger(ConsentService.class);

    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final JobPostingRepository jobPostingRepository;
    private final InterviewSessionRepository sessionRepository;
    private final FileStorageService fileStorageService;
    private final CacheService cacheService;
    private final SseNotificationService sseNotificationService;
    private final UserMapper userMapper;
    private final ApplicationMapper applicationMapper;
    private final InterviewMapper interviewMapper;
    private final Clock clock;

    public ConsentService(UserRepository userRepository, ApplicationRepository applicationRepository,
                          JobPostingRepository jobPostingRepository, InterviewSessionRepository sessionRepository,
                          FileStorageService fileStorageService, CacheService cacheService,
                          SseNotificationService sseNotificationService, UserMapper userMapper,
                          ApplicationMapper applicationMapper, InterviewMapper interviewMapper, Clock clock) {
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.jobPostingRepository = jobPostingRepository;
        this.sessionRepository = sessionRepository;
        this.fileStorageService = fileStorageService;
        this.cacheService = cacheService;
        this.sseNotificationService = sseNotificationService;
        this.userMapper = userMapper;
        this.applicationMapper = applicationMapper;
        this.interviewMapper = interviewMapper;
        this.clock = clock;
    }

    /**
     * Yetenek havuzu rızasını günceller (yalnızca aday). Havuz araması rızayı her sorguda kullanıcı tablosundan
     * okuduğu için geri çekilen rıza hemen etkili olur.
     */
    @Transactional
    public UserResponse updateConsents(UserPrincipal principal, UpdateConsentsRequest request) {
        if (!principal.isCandidate()) {
            throw new AccessDeniedBusinessException("Yetenek havuzu rızası yalnızca aday hesapları içindir.");
        }
        User user = loadUser(principal);
        boolean consent = request.talentPoolConsent();
        if (user.isTalentPoolConsent() != consent) {
            user.setTalentPoolConsent(consent);
            // Rızanın verildiği an saklanır; geri çekilince temizlenir
            user.setTalentPoolConsentAt(consent ? clock.instant() : null);
        }
        return userMapper.toResponse(user);
    }

    /**
     * Erişim hakkı: kullanıcının sistemdeki verileri. Aday için başvurular (AI analizi dahil) ve mülakat
     * oturumları da eklenir; İK için bu listeler boştur (İK'nın ilanları kişisel veri değildir, yüklediği
     * CV'ler ise adaylara aittir). Şifre hash'i, CV metni ve vektörler yanıta konmaz.
     */
    @Transactional(readOnly = true)
    public UserDataExportResponse exportData(UserPrincipal principal) {
        User user = loadUser(principal);
        if (!principal.isCandidate()) {
            return new UserDataExportResponse(userMapper.toResponse(user), List.of(), List.of(), clock.instant());
        }
        return new UserDataExportResponse(
                userMapper.toResponse(user),
                applicationRepository.findAllForExport(user.getId()).stream().map(applicationMapper::toDetail).toList(),
                sessionRepository.findAllForExport(user.getId()).stream().map(interviewMapper::toSessionResponse).toList(),
                clock.instant());
    }

    /**
     * Silme hakkı: hesap ve ilişkili tüm veriler kalıcı olarak silinir.
     * <ul>
     *   <li>Aday: başvuruları ve mülakat oturumları (veritabanında ON DELETE CASCADE), profil CV'si ve başvuru
     *       PDF'leri.</li>
     *   <li>İK: ilanları (silindiği için artık kimseye görünmez, yani kapanmış olur), bu ilanlara yapılan tüm
     *       başvurular, toplu yüklemeler ve ilgili PDF'ler.</li>
     * </ul>
     * PDF'ler commit'ten SONRA silinir: transaction geri alınırsa dosyalar yerinde kalır.
     * Kullanıcının JWT'si bir sonraki istekte geçersiz olur (filtre kullanıcının hâlâ var olduğunu kontrol eder).
     */
    @Transactional
    public void deleteAccount(UserPrincipal principal) {
        User user = loadUser(principal);
        Long userId = user.getId();
        // Silmeden önce yalnızca id ve dosya anahtarları okunur (entity değil): kullanıcıya bağlı entity'ler
        // persistence context'te yüklü olursa Hibernate silinen kullanıcıya referans yüzünden flush'ı reddeder.
        // Bağlı kayıtların kendisini veritabanı siler (ON DELETE CASCADE).

        List<String> fileKeys = new ArrayList<>();
        if (user.getProfileCvFileKey() != null) {
            fileKeys.add(user.getProfileCvFileKey());
        }
        if (principal.isRecruiter()) {
            fileKeys.addAll(applicationRepository.findCvFileKeysByRecruiterId(userId));
            jobPostingRepository.findIdsByRecruiterId(userId).forEach(cacheService::evictJob);
            // Silinen ilanlar diğer adayların öneri listelerinde olabilir
            cacheService.clearAfterCommit(CacheConfig.RECOMMENDED_JOBS);
        } else {
            fileKeys.addAll(applicationRepository.findCvFileKeysByCandidateId(userId));
            // Adayın başvurduğu ilanların istatistikleri değişir
            applicationRepository.findJobIdsByCandidateId(userId).forEach(jobId -> cacheService.evictAfterCommit(CacheConfig.JOB_STATS, jobId));
            cacheService.evictAfterCommit(CacheConfig.RECOMMENDED_JOBS, userId);
        }

        userRepository.delete(user);
        userRepository.flush();

        AfterCommit.run(() -> {
            fileKeys.stream().filter(Objects::nonNull).distinct().forEach(this::deleteFileQuietly);
            sseNotificationService.disconnect(userId);
            log.info("Kullanıcı {} hesabı ve verileri silindi ({} dosya)", userId, fileKeys.size());
        });
    }

    private void deleteFileQuietly(String key) {
        try {
            fileStorageService.delete(key);
        } catch (RuntimeException e) {
            // Kayıt silindi; dosya silinemezse yalnızca loglanır (kullanıcıya hata dönmek silmeyi geri almaz)
            log.warn("Silinen hesaba ait dosya {} silinemedi", key, e);
        }
    }

    private User loadUser(UserPrincipal principal) {
        return userRepository.findById(principal.id())
                .orElseThrow(() -> new ResourceNotFoundException("Kullanıcı bulunamadı."));
    }
}
