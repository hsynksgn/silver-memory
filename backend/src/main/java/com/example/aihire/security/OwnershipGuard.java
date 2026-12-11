package com.example.aihire.security;

import com.example.aihire.entity.Application;
import com.example.aihire.entity.BatchUpload;
import com.example.aihire.entity.InterviewSession;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.exception.ResourceNotFoundException;
import com.example.aihire.repository.ApplicationRepository;
import com.example.aihire.repository.BatchUploadRepository;
import com.example.aihire.repository.InterviewSessionRepository;
import com.example.aihire.repository.JobPostingRepository;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Kaynak sahipliği kontrolleri (spesifikasyon Bölüm 7 — Yetkilendirma Matrisi).
 * <p>
 * Rol kontrolü ({@code @PreAuthorize}) "bu kullanıcı türü bu işlemi yapabilir mi?" sorusunu,
 * bu sınıf ise "bu kullanıcı BU kayıt üzerinde işlem yapabilir mi?" sorusunu yanıtlar (IDOR koruması).
 * <p>
 * Kural: sahiplik ihlalinde kayıt yokmuş gibi {@code 404} döner ve mesaj kaydın var olup
 * olmamasından bağımsızdır; böylece başka kullanıcıların kayıt id'leri tahmin edilerek yoklanamaz.
 * <p>
 * Metotlar kaydı sahiplik için gereken ilişkilerle (JOIN FETCH) yükleyip döner; servis aynı kaydı
 * ikinci kez sorgulamaz. Servisin transaction'ı içinde çağrıldığında dönen entity yönetilen (managed) durumdadır.
 */
@Component
public class OwnershipGuard {

    private final JobPostingRepository jobPostingRepository;
    private final ApplicationRepository applicationRepository;
    private final InterviewSessionRepository interviewSessionRepository;
    private final BatchUploadRepository batchUploadRepository;

    public OwnershipGuard(JobPostingRepository jobPostingRepository,
                          ApplicationRepository applicationRepository,
                          InterviewSessionRepository interviewSessionRepository,
                          BatchUploadRepository batchUploadRepository) {
        this.jobPostingRepository = jobPostingRepository;
        this.applicationRepository = applicationRepository;
        this.interviewSessionRepository = interviewSessionRepository;
        this.batchUploadRepository = batchUploadRepository;
    }

    // =====================================================================
    // İlanlar
    // =====================================================================

    /**
     * İlan güncelleme/kapatma, istatistik, karşılaştırma matrisi, eşleşen adaylar, toplu yükleme:
     * yalnızca ilanı açan İK.
     */
    public JobPosting requireOwnedJob(Long jobId, UserPrincipal user) {
        JobPosting job = jobPostingRepository.findWithRecruiterById(jobId)
                .orElseThrow(() -> jobNotFound(jobId));
        if (!user.isRecruiter() || !isSameUser(job.getRecruiter(), user)) {
            throw jobNotFound(jobId);
        }
        return job;
    }

    // =====================================================================
    // Başvurular
    // =====================================================================

    /**
     * Başvuru detayı, CV indirme, yeniden analiz:
     * aday yalnızca kendi başvurusunu, İK yalnızca kendi ilanına yapılan başvuruyu görür.
     */
    public Application requireApplicationAccess(Long applicationId, UserPrincipal user) {
        Application application = loadApplication(applicationId);
        boolean allowed = user.isCandidate()
                ? isSameUser(application.getCandidate(), user)
                : user.isRecruiter() && isSameUser(application.getJob().getRecruiter(), user);
        if (!allowed) {
            throw applicationNotFound(applicationId);
        }
        return application;
    }

    /** Başvuru geri çekme, mülakat başlatma: yalnızca başvuru sahibi aday. */
    public Application requireCandidateOwnedApplication(Long applicationId, UserPrincipal user) {
        Application application = loadApplication(applicationId);
        if (!user.isCandidate() || !isSameUser(application.getCandidate(), user)) {
            throw applicationNotFound(applicationId);
        }
        return application;
    }

    /** Başvuru kararı (SHORTLISTED / REJECTED): yalnızca ilan sahibi İK. */
    public Application requireRecruiterOwnedApplication(Long applicationId, UserPrincipal user) {
        Application application = loadApplication(applicationId);
        if (!user.isRecruiter() || !isSameUser(application.getJob().getRecruiter(), user)) {
            throw applicationNotFound(applicationId);
        }
        return application;
    }

    // =====================================================================
    // Mülakat oturumları
    // =====================================================================

    /**
     * Mülakat raporu görüntüleme:
     * aday kendi oturumunu; İK ise kendi ilanındaki başvuruya ait VE aday tarafından paylaşılmış oturumu görür.
     */
    public InterviewSession requireSessionView(Long sessionId, UserPrincipal user) {
        InterviewSession session = loadSession(sessionId);
        Application application = session.getApplication();
        boolean allowed = user.isCandidate()
                ? isSameUser(application.getCandidate(), user)
                : user.isRecruiter()
                  && session.isSharedWithRecruiter()
                  && isSameUser(application.getJob().getRecruiter(), user);
        if (!allowed) {
            throw sessionNotFound(sessionId);
        }
        return session;
    }

    /** Cevap gönderme, paylaşımı açma/kapama: yalnızca oturumun sahibi aday. */
    public InterviewSession requireCandidateOwnedSession(Long sessionId, UserPrincipal user) {
        InterviewSession session = loadSession(sessionId);
        if (!user.isCandidate() || !isSameUser(session.getApplication().getCandidate(), user)) {
            throw sessionNotFound(sessionId);
        }
        return session;
    }

    // =====================================================================
    // Toplu yüklemeler
    // =====================================================================

    /** Batch durumu: yalnızca yüklemeyi yapan İK. */
    public BatchUpload requireOwnedBatch(Long batchId, UserPrincipal user) {
        if (!user.isRecruiter()) {
            throw batchNotFound(batchId);
        }
        // Sahiplik sorgunun içinde kontrol edilir: başkasının batch'i için kayıt hiç dönmez
        return batchUploadRepository.findByIdAndRecruiterId(batchId, user.id())
                .orElseThrow(() -> batchNotFound(batchId));
    }

    // =====================================================================
    // Yardımcılar
    // =====================================================================

    private Application loadApplication(Long applicationId) {
        return applicationRepository.findDetailById(applicationId)
                .orElseThrow(() -> applicationNotFound(applicationId));
    }

    private InterviewSession loadSession(Long sessionId) {
        return interviewSessionRepository.findDetailById(sessionId)
                .orElseThrow(() -> sessionNotFound(sessionId));
    }

    /** İK yüklemelerinde aday boştur (null); bu durumda hiçbir aday sahip sayılmaz. */
    private static boolean isSameUser(User owner, UserPrincipal user) {
        return owner != null && user.id() != null && Objects.equals(owner.getId(), user.id());
    }

    private static ResourceNotFoundException jobNotFound(Long id) {
        return ResourceNotFoundException.of("İlan", id);
    }

    private static ResourceNotFoundException applicationNotFound(Long id) {
        return ResourceNotFoundException.of("Başvuru", id);
    }

    private static ResourceNotFoundException sessionNotFound(Long id) {
        return ResourceNotFoundException.of("Mülakat oturumu", id);
    }

    private static ResourceNotFoundException batchNotFound(Long id) {
        return ResourceNotFoundException.of("Toplu yükleme", id);
    }
}
