package com.example.aihire.entity;

import com.example.aihire.entity.json.RoadmapWeek;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.util.VectorUtils;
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
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Array;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;

/**
 * Bir ilana yapılan başvuru. "applications" tablosuna eşlenir.
 * <p>
 * İki kaynaktan gelebilir:
 * <ul>
 *   <li>{@link ApplicationSource#SELF_APPLIED}: aday kendi hesabıyla başvurdu, {@code candidate} doludur.</li>
 *   <li>{@link ApplicationSource#RECRUITER_UPLOAD}: İK toplu yükledi, {@code candidate} boştur;
 *       aday adı/e-postası CV'den çıkarılıp {@code candidateFullName}/{@code candidateEmail} alanlarına yazılır.</li>
 * </ul>
 */
@Entity
@Table(name = "applications")
@Getter
@Setter
@NoArgsConstructor
public class Application {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false)
    private JobPosting job;

    /** Başvuran aday; İK yüklemelerinde boştur. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "candidate_id")
    private User candidate;

    /** Toplu yüklemeden geldiyse bağlı olduğu batch işi. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "batch_id")
    private BatchUpload batch;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationSource source;

    @Column(name = "candidate_full_name", length = 100)
    private String candidateFullName;

    @Column(name = "candidate_email", length = 150)
    private String candidateEmail;

    /** Orijinal PDF'in depolama anahtarı (UUID tabanlı dosya adı). */
    @Column(name = "cv_file_key", nullable = false, length = 100)
    private String cvFileKey;

    /** PDF içeriğinin SHA-256 özeti (64 hex karakter); aynı dosyanın tekrar yüklenmesini engeller. */
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "cv_hash", nullable = false, length = 64)
    private String cvHash;

    /** PDF'ten çıkarılan ham CV metni (maskelenmemiş hali; yalnızca veritabanında tutulur). */
    @Column(name = "cv_raw_text", nullable = false, columnDefinition = "text")
    private String cvRawText;

    /** CV metninin embedding vektörü; yetenek havuzu aramasında kullanılır. */
    @JdbcTypeCode(SqlTypes.VECTOR)
    @Array(length = VectorUtils.DIMENSIONS)
    @Column(name = "cv_embedding")
    private float[] cvEmbedding;

    /** Bu başvurunun yetenek havuzu aramalarına dahil edilip edilemeyeceği. İK yüklemelerinde daima false. */
    @Column(name = "talent_pool_consent", nullable = false)
    private boolean talentPoolConsent = false;

    // ----------------------- Yapay zekâ analiz sonuçları -----------------------

    /** Uyum skoru (0..100). Analiz bitene kadar boştur. */
    @Column(name = "ai_match_score")
    private Integer aiMatchScore;

    /** Skorun 2-4 cümlelik gerekçesi (açıklanabilirlik için). */
    @Column(name = "ai_score_rationale", columnDefinition = "text")
    private String aiScoreRationale;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_matched_skills", columnDefinition = "jsonb")
    private List<String> aiMatchedSkills;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_strengths", columnDefinition = "jsonb")
    private List<String> aiStrengths;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_missing_skills", columnDefinition = "jsonb")
    private List<String> aiMissingSkills;

    @Column(name = "ai_summary", columnDefinition = "text")
    private String aiSummary;

    /** 4 haftalık kariyer yol haritası. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "career_roadmap", columnDefinition = "jsonb")
    private List<RoadmapWeek> careerRoadmap;

    /** Adayın CV'sindeki projelere dayalı 3 doğrulama sorusu. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "project_verification_questions", columnDefinition = "jsonb")
    private List<String> projectVerificationQuestions;

    /** Skor ile ilan yetkinlikleri arasında olağandışı tutarsızlık varsa true (prompt injection şüphesi). */
    @Column(name = "suspicious_score", nullable = false)
    private boolean suspiciousScore = false;

    /** Analizi üreten modelin adı (hangi sonucun hangi modelden geldiğini izlemek için). */
    @Column(name = "ai_model_version", length = 50)
    private String aiModelVersion;

    /** Kaç kez analiz denendiği (en fazla 3 yeniden deneme). */
    @Column(name = "analysis_attempts", nullable = false)
    private int analysisAttempts = 0;

    /** Analiz başarısız olursa kullanıcıya gösterilebilecek hata mesajı. */
    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ApplicationStatus status = ApplicationStatus.PROCESSING;

    /**
     * Optimistic lock sürüm numarası.
     * İki istek aynı başvuruyu aynı anda güncellemeye çalışırsa ikincisi hata alır.
     */
    @Version
    @Column(nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "applied_at", nullable = false, updatable = false)
    private Instant appliedAt;

    @Column(name = "analyzed_at")
    private Instant analyzedAt;

    /** İK'nın SHORTLISTED/REJECTED kararını verdiği an. */
    @Column(name = "decided_at")
    private Instant decidedAt;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Application other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return Application.class.hashCode();
    }
}
