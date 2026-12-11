package com.example.aihire.repository;

import com.example.aihire.entity.InterviewSession;
import com.example.aihire.enums.InterviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Mülakat oturumları (interview_sessions) için veri erişimi.
 */
public interface InterviewSessionRepository extends JpaRepository<InterviewSession, Long> {

    /**
     * Oturumu; turları, başvurusu, başvurunun ilanı, ilanın sahibi ve adayla birlikte tek sorguda yükler.
     * Rapor ekranı ve sahiplik kontrolleri (aday sahibi mi, İK ilan sahibi mi) için gereken her şey gelir.
     * DISTINCT: turlarla JOIN edildiğinde aynı oturumun birden fazla kez dönmesini engeller.
     */
    @Query("""
            SELECT DISTINCT s FROM InterviewSession s
            JOIN FETCH s.application a
            JOIN FETCH a.job j
            JOIN FETCH j.recruiter
            LEFT JOIN FETCH a.candidate
            LEFT JOIN FETCH s.turns
            WHERE s.id = :id
            """)
    Optional<InterviewSession> findDetailById(@Param("id") Long id);

    /** Başvuruya ait oturumlar, en yeniden eskiye. */
    List<InterviewSession> findByApplicationIdOrderByStartedAtDesc(Long applicationId);

    /** Bir başvuru için açılmış toplam oturum sayısı (en fazla 3 kuralı için). */
    long countByApplicationId(Long applicationId);

    /** Başvurunun belirtilen durumda (örn. IN_PROGRESS) oturumu var mı? */
    boolean existsByApplicationIdAndStatus(Long applicationId, InterviewStatus status);

    /**
     * Adayın tüm mülakat oturumları turlarıyla birlikte (veri dışa aktarma için), en yeniden eskiye.
     * DISTINCT: turlarla JOIN'de aynı oturumun tekrar dönmesini engeller.
     */
    @Query("""
            SELECT DISTINCT s FROM InterviewSession s
            JOIN FETCH s.application a
            LEFT JOIN FETCH s.turns
            WHERE a.candidate.id = :candidateId
            ORDER BY s.startedAt DESC
            """)
    List<InterviewSession> findAllForExport(@Param("candidateId") Long candidateId);

    /**
     * Süresi dolmuş aktif oturumları EXPIRED yapar (zamanlanmış iş).
     * Toplu güncelleme {@code @Version}'ı kendiliğinden artırmaz; sürüm elle artırılır ki o anda işlenen bir
     * cevabın yazımı optimistic lock ile çakışma olarak yakalansın.
     *
     * @return EXPIRED yapılan oturum sayısı
     */
    @Modifying
    @Query("""
            UPDATE InterviewSession s
            SET s.status = :expired, s.version = s.version + 1
            WHERE s.status = :active AND s.expiresAt < :now
            """)
    int expireDue(@Param("now") Instant now, @Param("active") InterviewStatus active,
                  @Param("expired") InterviewStatus expired);
}
