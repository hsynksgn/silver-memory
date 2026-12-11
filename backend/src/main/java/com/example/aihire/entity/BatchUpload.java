package com.example.aihire.entity;

import com.example.aihire.enums.BatchStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/**
 * İK'nın toplu CV yükleme işi. "batch_uploads" tablosuna eşlenir.
 * <p>
 * Sayaçlar her dosya işlendiğinde güncellenir ve SSE ile İK'ya ilerleme olarak gönderilir.
 * Bağlantı koparsa istemci bu kayıttan güncel durumu okur.
 */
@Entity
@Table(name = "batch_uploads")
@Getter
@Setter
@NoArgsConstructor
public class BatchUpload {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recruiter_id", nullable = false)
    private User recruiter;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private JobPosting job;

    /** Yüklenen toplam dosya sayısı (1..15). */
    @Column(name = "total_files", nullable = false)
    private int totalFiles;

    @Column(name = "completed_count", nullable = false)
    private int completedCount = 0;

    @Column(name = "failed_count", nullable = false)
    private int failedCount = 0;

    /** Aynı ilana daha önce yüklenmiş olduğu için atlanan dosya sayısı. */
    @Column(name = "duplicate_count", nullable = false)
    private int duplicateCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BatchStatus status = BatchStatus.PROCESSING;

    /** İK'nın "adayların açık rızası alınmıştır" beyanını verdiği an. */
    @Column(name = "consent_declared_at", nullable = false)
    private Instant consentDeclaredAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    /** İşlenmiş (başarılı + başarısız + tekrar eden) dosya sayısı. */
    public int processedCount() {
        return completedCount + failedCount + duplicateCount;
    }

    /** Tüm dosyalar işlendiyse true döner. */
    public boolean isFinished() {
        return processedCount() >= totalFiles;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BatchUpload other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return BatchUpload.class.hashCode();
    }
}
