package com.example.aihire.repository;

import com.example.aihire.entity.BatchUpload;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

/**
 * Toplu yükleme işleri (batch_uploads) için veri erişimi.
 */
public interface BatchUploadRepository extends JpaRepository<BatchUpload, Long> {

    /**
     * Batch'i yalnızca sahibi olan İK için döner.
     * Başka bir İK'nın batch'i istenirse boş döner; servis bunu 404'e çevirir
     * (kaydın var olduğu bile sızdırılmaz).
     */
    Optional<BatchUpload> findByIdAndRecruiterId(Long id, Long recruiterId);

    /**
     * Sayaçları veritabanında atomik olarak artırır. Aynı batch'in dosyaları paralel iş parçacıklarında
     * işlendiği için "oku → artır → yaz" yapılsaydı eşzamanlı güncellemeler birbirini ezerdi.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE BatchUpload b
            SET b.completedCount = b.completedCount + :completed,
                b.failedCount = b.failedCount + :failed,
                b.duplicateCount = b.duplicateCount + :duplicate
            WHERE b.id = :id
            """)
    int incrementCounts(@Param("id") Long id, @Param("completed") int completed,
                        @Param("failed") int failed, @Param("duplicate") int duplicate);

    /**
     * Tüm dosyalar işlendiyse batch'i bitirir. Koşul ({@code status = PROCESSING}) sayesinde batch yalnızca
     * bir kez bitirilir; dönen 1 değeri "bitiren bu çağrı" demektir ve BATCH_COMPLETED olayı yalnızca bir kez gönderilir.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE BatchUpload b
            SET b.status = CASE WHEN b.failedCount > 0
                                THEN com.example.aihire.enums.BatchStatus.COMPLETED_WITH_ERRORS
                                ELSE com.example.aihire.enums.BatchStatus.COMPLETED END,
                b.finishedAt = :now
            WHERE b.id = :id
              AND b.status = com.example.aihire.enums.BatchStatus.PROCESSING
              AND b.completedCount + b.failedCount + b.duplicateCount >= b.totalFiles
            """)
    int finishIfComplete(@Param("id") Long id, @Param("now") Instant now);
}
