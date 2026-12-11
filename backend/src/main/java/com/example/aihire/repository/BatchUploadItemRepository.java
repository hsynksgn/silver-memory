package com.example.aihire.repository;

import com.example.aihire.entity.BatchUploadItem;
import com.example.aihire.enums.BatchItemStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Toplu yükleme dosyaları.
 */
public interface BatchUploadItemRepository extends JpaRepository<BatchUploadItem, Long> {

    /** Batch durum ekranı: dosyalar, oluşan başvurularla birlikte (LEFT JOIN: başvurusu olmayanlar da gelir). */
    @Query("""
            SELECT i FROM BatchUploadItem i
            LEFT JOIN FETCH i.application
            WHERE i.batch.id = :batchId
            ORDER BY i.id
            """)
    List<BatchUploadItem> findByBatchIdWithApplication(@Param("batchId") Long batchId);

    /** Başvurunun geldiği dosya kaydı (analiz bitince batch sayacını güncellemek için). */
    Optional<BatchUploadItem> findByApplicationId(Long applicationId);

    /** Sunucu yeniden başlatıldığında yarım kalan dosyalar. */
    List<BatchUploadItem> findByStatus(BatchItemStatus status);

    /**
     * Dosya sonucunu yalnızca hâlâ PENDING ise yazar (aynı dosyanın iki kez sayılmasını engeller).
     *
     * @return güncellenen satır sayısı (0 → zaten işlenmiş)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE BatchUploadItem i
            SET i.status = :status, i.errorMessage = :errorMessage, i.processedAt = :now
            WHERE i.id = :id AND i.status = com.example.aihire.enums.BatchItemStatus.PENDING
            """)
    int finishPending(@Param("id") Long id, @Param("status") BatchItemStatus status,
                      @Param("errorMessage") String errorMessage, @Param("now") Instant now);
}
