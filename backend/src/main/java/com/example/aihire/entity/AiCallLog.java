package com.example.aihire.entity;

import com.example.aihire.enums.AiOperation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

/**
 * Bir yapay zekâ çağrısının maliyet ve performans kaydı. "ai_call_logs" tablosuna eşlenir.
 * <p>
 * KVKK gereği bu tabloda prompt veya yanıt içeriği (kişisel veri) SAKLANMAZ;
 * yalnızca süre, token sayısı ve başarı bilgisi tutulur.
 */
@Entity
@Table(name = "ai_call_logs")
@Getter
@Setter
@NoArgsConstructor
public class AiCallLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AiOperation operation;

    /** Çağrılan modelin adı. */
    @Column(nullable = false, length = 50)
    private String model;

    @Column(name = "prompt_tokens")
    private Integer promptTokens;

    @Column(name = "output_tokens")
    private Integer outputTokens;

    /** Çağrının toplam süresi (milisaniye, retry'lar dahil). */
    @Column(name = "latency_ms", nullable = false)
    private int latencyMs;

    @Column(nullable = false)
    private boolean success;

    /** Son HTTP durum kodu (başarısız çağrılarda hatanın nedenini görmek için). */
    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AiCallLog other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    @Override
    public int hashCode() {
        return AiCallLog.class.hashCode();
    }
}
