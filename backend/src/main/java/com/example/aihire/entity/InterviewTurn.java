package com.example.aihire.entity;

import com.example.aihire.entity.json.TurnFeedback;
import com.example.aihire.enums.DifficultyLevel;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Mülakat oturumundaki tek bir soru-cevap turu. "interview_turns" tablosuna eşlenir.
 * <p>
 * Soru üretildiğinde kayıt oluşturulur (cevap alanları boş), aday cevapladığında
 * cevap, puan ve geri bildirim alanları doldurulur.
 */
@Entity
@Table(name = "interview_turns")
@Getter
@Setter
@NoArgsConstructor
public class InterviewTurn {

    /** Cevap metninin azami uzunluğu (veritabanında da CHECK ile korunur). */
    public static final int MAX_ANSWER_LENGTH = 5000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private InterviewSession session;

    /** Tur sırası (1..5). Aynı oturumda aynı numara iki kez olamaz. */
    @Column(name = "turn_number", nullable = false)
    private int turnNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DifficultyLevel difficulty;

    /** Sorunun dayandığı CV projesi veya teknolojisi. */
    @Column(name = "referenced_cv_project", length = 200)
    private String referencedCvProject;

    @Column(name = "question_text", nullable = false, columnDefinition = "text")
    private String questionText;

    @Column(name = "candidate_answer", columnDefinition = "text")
    private String candidateAnswer;

    /** Cevabın yapay zekâ puanı (0..100). */
    @Column(name = "ai_score")
    private Integer aiScore;

    /** Doğru noktalar, kaçırılan kavramlar ve ideal yaklaşım (jsonb). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_feedback", columnDefinition = "jsonb")
    private TurnFeedback aiFeedback;

    /** Sorunun adaya sorulduğu an. */
    @CreationTimestamp
    @Column(name = "asked_at", nullable = false, updatable = false)
    private Instant askedAt;

    @Column(name = "answered_at")
    private Instant answeredAt;

    /** Adayın cevaba harcadığı süre (saniye); istemci gönderir, rapor amaçlıdır. */
    @Column(name = "time_spent_seconds")
    private Integer timeSpentSeconds;

    /** Tur cevaplandıysa true. */
    public boolean isAnswered() {
        return candidateAnswer != null;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof InterviewTurn other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return InterviewTurn.class.hashCode();
    }
}
