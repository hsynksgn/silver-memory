package com.example.aihire.entity;

import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.enums.InterviewStatus;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Adaptif mülakat simülasyonu oturumu. "interview_sessions" tablosuna eşlenir.
 * <p>
 * Bir oturum 5 turdan ({@link InterviewTurn}) oluşur ve MEDIUM zorlukla başlar.
 */
@Entity
@Table(name = "interview_sessions")
@Getter
@Setter
@NoArgsConstructor
public class InterviewSession {

    /** Bir oturumdaki toplam tur sayısı. */
    public static final int TOTAL_TURNS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    /** Sıradaki sorunun zorluk seviyesi. */
    @Enumerated(EnumType.STRING)
    @Column(name = "current_difficulty", nullable = false, length = 20)
    private DifficultyLevel currentDifficulty = DifficultyLevel.MEDIUM;

    /** Cevap beklenen turun numarası (1..5). */
    @Column(name = "current_turn", nullable = false)
    private int currentTurn = 1;

    /** Oturum tamamlanınca hesaplanan zorluk ağırlıklı genel skor (0..100). */
    @Column(name = "overall_score")
    private Integer overallScore;

    /** Oturum sonu genel değerlendirme metni. */
    @Column(name = "summary_feedback", columnDefinition = "text")
    private String summaryFeedback;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InterviewStatus status = InterviewStatus.IN_PROGRESS;

    /** Aday raporu ilan sahibi İK ile paylaştıysa true. Varsayılan: paylaşılmaz. */
    @Column(name = "shared_with_recruiter", nullable = false)
    private boolean sharedWithRecruiter = false;

    /** Optimistic lock: aynı anda gelen iki cevabın ikisinin de işlenmesini engeller. */
    @Version
    @Column(nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    /** Bu andan sonra oturum EXPIRED sayılır. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    /**
     * Oturumun turları, tur numarasına göre sıralı.
     * cascade + orphanRemoval: tur ekleme/silme oturum üzerinden yönetilir.
     */
    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("turnNumber ASC")
    private List<InterviewTurn> turns = new ArrayList<>();

    /** İki yönlü ilişkiyi tutarlı tutarak yeni bir tur ekler. */
    public void addTurn(InterviewTurn turn) {
        turns.add(turn);
        turn.setSession(this);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof InterviewSession other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return InterviewSession.class.hashCode();
    }
}
