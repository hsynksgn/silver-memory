package com.example.aihire.repository;

import com.example.aihire.entity.JobPosting;
import com.example.aihire.repository.projection.JobSimilarity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * İş ilanları (job_postings) için veri erişimi.
 * <p>
 * {@link JpaSpecificationExecutor}: başlık, şirket, yetkinlik gibi dinamik filtrelerin
 * çalışma anında birleştirilmesini sağlar (Faz 4'teki JobPostingSpecification ile).
 */
public interface JobPostingRepository extends JpaRepository<JobPosting, Long>, JpaSpecificationExecutor<JobPosting> {

    /**
     * İlanı, açan İK uzmanıyla birlikte TEK sorguda yükler.
     * open-in-view kapalı olduğu için lazy recruiter alanına transaction dışında
     * erişmek hata verir; JOIN FETCH bunu önler.
     */
    @Query("SELECT j FROM JobPosting j JOIN FETCH j.recruiter WHERE j.id = :id")
    Optional<JobPosting> findWithRecruiterById(@Param("id") Long id);

    /** İK uzmanının kendi ilanları (aktif ve kapalı), sayfalı. */
    Page<JobPosting> findByRecruiterId(Long recruiterId, Pageable pageable);

    /** Sahiplik kontrolü: ilan bu İK'ya mı ait? */
    boolean existsByIdAndRecruiterId(Long id, Long recruiterId);

    /**
     * Adayın profil vektörüne en yakın AKTİF ilanları döner (semantik öneri).
     * <p>
     * {@code <=>} pgvector'ün kosinüs UZAKLIĞI operatörüdür; küçük değer = daha benzer.
     * Benzerlik skoru {@code 1 - uzaklık} olarak hesaplanır.
     * ORDER BY ifadesi doğrudan {@code embedding <=> vektör} olduğu için HNSW indeksi kullanılabilir.
     *
     * @param embedding {@code VectorUtils.toPgVector(...)} ile metne çevrilmiş vektör
     * @param limit     dönecek en fazla ilan sayısı
     */
    @Query(value = """
            SELECT j.id AS "jobId",
                   1 - (j.embedding <=> CAST(:embedding AS vector)) AS "similarity"
            FROM job_postings j
            WHERE j.is_active = TRUE
              AND j.embedding IS NOT NULL
            ORDER BY j.embedding <=> CAST(:embedding AS vector)
            LIMIT :limit
            """, nativeQuery = true)
    List<JobSimilarity> findMostSimilarActiveJobs(@Param("embedding") String embedding,
                                                  @Param("limit") int limit);

    /**
     * Embedding'i henüz üretilmemiş ilanlar (oluşturma/güncelleme sonrası arka plan işi başarısız olduysa
     * veya kuyruk doluydu). Periyodik telafi işi bunları tamamlar.
     */
    List<JobPosting> findTop20ByEmbeddingIsNullOrderByIdAsc();

    /** İK'nın tüm ilanlarının id'leri (hesap silinirken cache temizliği için). */
    @Query("SELECT j.id FROM JobPosting j WHERE j.recruiter.id = :recruiterId")
    List<Long> findIdsByRecruiterId(@Param("recruiterId") Long recruiterId);
}
