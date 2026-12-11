package com.example.aihire.repository;

import com.example.aihire.entity.Application;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.repository.projection.StatusCount;
import com.example.aihire.repository.projection.TalentPoolMatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Başvurular (applications) için veri erişimi.
 */
public interface ApplicationRepository extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application> {

    /**
     * Başvuruyu ilanı, ilanın sahibi İK ve (varsa) adayla birlikte tek sorguda yükler.
     * Sahiplik kontrolleri ve detay ekranı için kullanılır.
     * Aday İK yüklemelerinde boş olduğu için LEFT JOIN kullanılır.
     */
    @Query("""
            SELECT a FROM Application a
            JOIN FETCH a.job j
            JOIN FETCH j.recruiter
            LEFT JOIN FETCH a.candidate
            WHERE a.id = :id
            """)
    Optional<Application> findDetailById(@Param("id") Long id);

    /**
     * Adayın kendi başvuruları, ilan bilgisiyle birlikte, sayfalı.
     * {@code @EntityGraph} sayfalamayla uyumlu şekilde ilanı aynı sorguda yükler.
     */
    @EntityGraph(attributePaths = "job")
    Page<Application> findByCandidateId(Long candidateId, Pageable pageable);

    /** Adayın bu ilana daha önce başvurup başvurmadığı. */
    boolean existsByCandidateIdAndJobId(Long candidateId, Long jobId);

    /** Aynı PDF'in (aynı SHA-256) bu ilana daha önce yüklenip yüklenmediği. */
    boolean existsByJobIdAndCvHash(Long jobId, String cvHash);

    /** Bir batch işine ait başvurular (batch durum ekranı için). */
    List<Application> findByBatchIdOrderByIdAsc(Long batchId);

    /**
     * Karşılaştırma matrisi: ilandaki belirtilen durumlardaki başvurular, skora göre azalan sırada.
     * Skoru olmayanlar (NULLS LAST) en sona konur.
     */
    @Query("""
            SELECT a FROM Application a
            LEFT JOIN FETCH a.candidate
            WHERE a.job.id = :jobId
              AND a.status IN :statuses
            ORDER BY a.aiMatchScore DESC NULLS LAST, a.id ASC
            """)
    List<Application> findForComparison(@Param("jobId") Long jobId,
                                        @Param("statuses") Collection<ApplicationStatus> statuses);

    /** İlan istatistikleri: duruma göre başvuru sayıları. */
    @Query("""
            SELECT a.status AS status, COUNT(a) AS count
            FROM Application a
            WHERE a.job.id = :jobId
            GROUP BY a.status
            """)
    List<StatusCount> countByStatusForJob(@Param("jobId") Long jobId);

    /** İlan istatistikleri: analiz edilmiş başvuruların ortalama skoru (hiç yoksa null). */
    @Query("""
            SELECT AVG(a.aiMatchScore)
            FROM Application a
            WHERE a.job.id = :jobId AND a.aiMatchScore IS NOT NULL
            """)
    Double averageScoreForJob(@Param("jobId") Long jobId);

    /**
     * Yetenek havuzu araması: ilan vektörüne en yakın adaylar.
     * <p>
     * Kurallar:
     * <ul>
     *   <li>Yalnızca hesabı olan ve yetenek havuzu rızası vermiş adaylar (u.talent_pool_consent).</li>
     *   <li>İK yüklemeleri (candidate_id boş) hiçbir zaman dahil edilmez.</li>
     *   <li>Geri çekilmiş başvurular ve aranan ilanın kendi başvuruları hariç tutulur.</li>
     *   <li>{@code DISTINCT ON (candidate_id)}: bir adayın birden fazla başvurusu varsa yalnızca
     *       ilana EN YAKIN olanı alınır; böylece her aday listede bir kez görünür.</li>
     * </ul>
     * İç sorgu aday başına en iyi eşleşmeyi seçer, dış sorgu sonuçları benzerliğe göre sıralar.
     */
    @Query(value = """
            SELECT t.candidate_id   AS "candidateId",
                   t.application_id AS "applicationId",
                   t.similarity     AS "similarity"
            FROM (
                SELECT DISTINCT ON (a.candidate_id)
                       a.candidate_id,
                       a.id AS application_id,
                       1 - (a.cv_embedding <=> CAST(:embedding AS vector)) AS similarity
                FROM applications a
                JOIN users u ON u.id = a.candidate_id
                WHERE a.candidate_id IS NOT NULL
                  AND u.talent_pool_consent = TRUE
                  AND a.cv_embedding IS NOT NULL
                  AND a.status <> 'WITHDRAWN'
                  AND a.job_id <> :jobId
                ORDER BY a.candidate_id, a.cv_embedding <=> CAST(:embedding AS vector)
            ) t
            ORDER BY t.similarity DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<TalentPoolMatch> findTalentPoolMatches(@Param("embedding") String embedding,
                                                @Param("jobId") Long jobId,
                                                @Param("limit") int limit);

    /** İK'nın ilan listesi için: verilen ilanların başvuru sayıları ({@code [jobId, count]} satırları). */
    @Query("""
            SELECT a.job.id, COUNT(a)
            FROM Application a
            WHERE a.job.id IN :jobIds
            GROUP BY a.job.id
            """)
    List<Object[]> countByJobIds(@Param("jobIds") Collection<Long> jobIds);

    /** İlan istatistikleri: skor dağılımı için analiz edilmiş başvuruların skorları. */
    @Query("SELECT a.aiMatchScore FROM Application a WHERE a.job.id = :jobId AND a.aiMatchScore IS NOT NULL")
    List<Integer> findScoresForJob(@Param("jobId") Long jobId);

    /** Sunucu yeniden başlatıldığında analizi yarım kalan başvurular. */
    List<Application> findByStatus(ApplicationStatus status);

    // =====================================================================
    // KVKK: veri dışa aktarma ve hesap silme
    // =====================================================================

    /** Adayın tüm başvuruları (ilanla birlikte), en yeniden eskiye; veri dışa aktarma için. */
    @Query("""
            SELECT a FROM Application a
            JOIN FETCH a.job
            WHERE a.candidate.id = :candidateId
            ORDER BY a.appliedAt DESC, a.id DESC
            """)
    List<Application> findAllForExport(@Param("candidateId") Long candidateId);

    /** Adayın başvurularına ait PDF dosya anahtarları (hesap silinirken dosyalar da silinir). */
    @Query("SELECT a.cvFileKey FROM Application a WHERE a.candidate.id = :candidateId")
    List<String> findCvFileKeysByCandidateId(@Param("candidateId") Long candidateId);

    /** Adayın başvurduğu ilanların id'leri (hesap silinirken istatistik cache'i temizlenir). */
    @Query("SELECT DISTINCT a.job.id FROM Application a WHERE a.candidate.id = :candidateId")
    List<Long> findJobIdsByCandidateId(@Param("candidateId") Long candidateId);

    /** İK'nın ilanlarına yapılan tüm başvuruların PDF dosya anahtarları (İK hesabı silinirken). */
    @Query("SELECT a.cvFileKey FROM Application a WHERE a.job.recruiter.id = :recruiterId")
    List<String> findCvFileKeysByRecruiterId(@Param("recruiterId") Long recruiterId);
}
