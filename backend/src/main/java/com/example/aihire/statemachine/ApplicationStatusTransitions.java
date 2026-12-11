package com.example.aihire.statemachine;

import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.exception.InvalidStateTransitionException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.example.aihire.enums.ApplicationStatus.ANALYZED;
import static com.example.aihire.enums.ApplicationStatus.FAILED;
import static com.example.aihire.enums.ApplicationStatus.PROCESSING;
import static com.example.aihire.enums.ApplicationStatus.REJECTED;
import static com.example.aihire.enums.ApplicationStatus.SHORTLISTED;
import static com.example.aihire.enums.ApplicationStatus.WITHDRAWN;

/**
 * Başvuru durum makinesi: hangi durumdan hangisine, kim tarafından geçilebileceğini tanımlar.
 *
 * <pre>
 * Mevcut durum                     İzin verilen geçiş        Kim
 * -------------------------------  ------------------------  ----------------
 * PROCESSING                       ANALYZED, FAILED          SYSTEM
 * FAILED                           PROCESSING (yeniden)      RECRUITER, CANDIDATE
 * ANALYZED                         SHORTLISTED, REJECTED     RECRUITER
 * SHORTLISTED <-> REJECTED         karar düzeltme            RECRUITER
 * PROCESSING, ANALYZED, FAILED     WITHDRAWN                 CANDIDATE
 * </pre>
 * <p>
 * Kural tablosu tek bir yerde durduğu için yeni bir durum eklendiğinde yalnızca bu sınıf değişir.
 * Aynı duruma geçiş (örn. SHORTLISTED -> SHORTLISTED) geçersiz sayılır; servis gereksiz bir
 * güncelleme yapmaz ve istemci 409 alır.
 */
public final class ApplicationStatusTransitions {

    /** Bir başvurunun en fazla kaç kez analiz edilebileceği (ilk deneme dahil). */
    public static final int MAX_ANALYSIS_ATTEMPTS = 3;

    /** Mülakat simülasyonu başlatılabilen durumlar (analiz tamamlanmış olmalı). */
    private static final Set<ApplicationStatus> INTERVIEW_ELIGIBLE = EnumSet.of(ANALYZED, SHORTLISTED, REJECTED);

    /** Kural tablosu: taraf -> (mevcut durum -> gidilebilecek durumlar). */
    private static final Map<TransitionActor, Map<ApplicationStatus, Set<ApplicationStatus>>> RULES =
            new EnumMap<>(TransitionActor.class);

    static {
        Map<ApplicationStatus, Set<ApplicationStatus>> system = new EnumMap<>(ApplicationStatus.class);
        system.put(PROCESSING, EnumSet.of(ANALYZED, FAILED));
        RULES.put(TransitionActor.SYSTEM, system);

        Map<ApplicationStatus, Set<ApplicationStatus>> recruiter = new EnumMap<>(ApplicationStatus.class);
        recruiter.put(ANALYZED, EnumSet.of(SHORTLISTED, REJECTED));
        recruiter.put(SHORTLISTED, EnumSet.of(REJECTED));
        recruiter.put(REJECTED, EnumSet.of(SHORTLISTED));
        recruiter.put(FAILED, EnumSet.of(PROCESSING));
        RULES.put(TransitionActor.RECRUITER, recruiter);

        Map<ApplicationStatus, Set<ApplicationStatus>> candidate = new EnumMap<>(ApplicationStatus.class);
        candidate.put(PROCESSING, EnumSet.of(WITHDRAWN));
        candidate.put(ANALYZED, EnumSet.of(WITHDRAWN));
        candidate.put(FAILED, EnumSet.of(PROCESSING, WITHDRAWN));
        RULES.put(TransitionActor.CANDIDATE, candidate);
    }

    private ApplicationStatusTransitions() {
        // Yardımcı sınıf: örneği oluşturulmaz
    }

    /**
     * Geçişin izinli olup olmadığını döner.
     *
     * @param from  mevcut durum
     * @param to    istenen durum
     * @param actor geçişi isteyen taraf
     */
    public static boolean isAllowed(ApplicationStatus from, ApplicationStatus to, TransitionActor actor) {
        return RULES.getOrDefault(actor, Map.of())
                .getOrDefault(from, Set.of())
                .contains(to);
    }

    /**
     * Geçiş izinli değilse {@link InvalidStateTransitionException} (409) fırlatır.
     * Servis katmanı durumu değiştirmeden önce bu metodu çağırır.
     */
    public static void validate(ApplicationStatus from, ApplicationStatus to, TransitionActor actor) {
        if (!isAllowed(from, to, actor)) {
            throw InvalidStateTransitionException.of(from, to);
        }
    }

    /** Başvuru için mülakat simülasyonu başlatılabilir mi? */
    public static boolean isInterviewEligible(ApplicationStatus status) {
        return INTERVIEW_ELIGIBLE.contains(status);
    }

    /**
     * Yeniden analiz hakkı kaldı mı? (FAILED -> PROCESSING geçişinde ayrıca kontrol edilir.)
     *
     * @param attemptsSoFar şimdiye kadar yapılan analiz denemesi sayısı
     */
    public static boolean canRetryAnalysis(int attemptsSoFar) {
        return attemptsSoFar < MAX_ANALYSIS_ATTEMPTS;
    }
}
