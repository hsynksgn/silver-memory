package com.example.aihire.entity;

import com.example.aihire.util.VectorUtils;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import org.hibernate.annotations.Array;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * İK uzmanının yayınladığı iş ilanı. "job_postings" tablosuna eşlenir.
 */
@Entity
@Table(name = "job_postings")
@Getter
@Setter
@NoArgsConstructor
public class JobPosting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * İlanı açan İK uzmanı.
     * LAZY: ilan yüklendiğinde İK bilgisi gerekmedikçe ayrıca sorgulanmaz.
     * open-in-view kapalı olduğu için ihtiyaç duyulan yerlerde JOIN FETCH kullanılır.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recruiter_id", nullable = false)
    private User recruiter;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(name = "company_name", nullable = false, length = 100)
    private String companyName;

    @Column(nullable = false, columnDefinition = "text")
    private String description;

    /** Aranan yetkinlikler; veritabanında jsonb dizi olarak saklanır (örn. ["Java","Docker"]). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "required_skills", nullable = false, columnDefinition = "jsonb")
    private List<String> requiredSkills = new ArrayList<>();

    @Column(name = "min_experience_years", nullable = false)
    private int minExperienceYears;

    /** false ise ilan kapatılmıştır; yeni başvuru alınmaz ve önerilerde çıkmaz. */
    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    /** İlan metninin (başlık + yetkinlikler + açıklama) embedding vektörü. */
    @JdbcTypeCode(SqlTypes.VECTOR)
    @Array(length = VectorUtils.DIMENSIONS)
    @Column(name = "embedding")
    private float[] embedding;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** İlanın kapatıldığı an; yeniden açılınca boşaltılır. */
    @Column(name = "closed_at")
    private Instant closedAt;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof JobPosting other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return JobPosting.class.hashCode();
    }
}
