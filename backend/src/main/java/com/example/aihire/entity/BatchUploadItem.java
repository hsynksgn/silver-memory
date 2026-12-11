package com.example.aihire.entity;

import com.example.aihire.enums.BatchItemStatus;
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
 * Toplu yüklemedeki tek bir dosya. "batch_upload_items" tablosuna eşlenir (V4).
 * <p>
 * Okunamayan veya tekrar eden dosyalar için başvuru oluşmadığından dosya bazında sonuç burada tutulur.
 */
@Entity
@Table(name = "batch_upload_items")
@Getter
@Setter
@NoArgsConstructor
public class BatchUploadItem {

    /** file_name kolonunun uzunluğu; daha uzun adlar kırpılır. */
    public static final int FILE_NAME_MAX_LENGTH = 255;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "batch_id", nullable = false)
    private BatchUpload batch;

    /** İstemcinin gönderdiği dosya adı; yalnızca İK'ya gösterilir, diskte dosya adı olarak kullanılmaz. */
    @Column(name = "file_name", nullable = false, length = FILE_NAME_MAX_LENGTH)
    private String fileName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BatchItemStatus status = BatchItemStatus.PENDING;

    /** Dosyadan oluşturulan başvuru ({@code PROCESSED} ise dolu). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "application_id")
    private Application application;

    /** Dosya okunamadıysa İK'ya gösterilecek neden. */
    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof BatchUploadItem other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return BatchUploadItem.class.hashCode();
    }
}
