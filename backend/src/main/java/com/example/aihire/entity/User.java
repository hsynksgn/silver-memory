package com.example.aihire.entity;

import com.example.aihire.enums.UserRole;
import com.example.aihire.util.VectorUtils;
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
import org.hibernate.annotations.Array;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/**
 * Sistemdeki kullanıcı (aday veya İK uzmanı). "users" tablosuna eşlenir.
 * <p>
 * Not: Entity'lerde Lombok {@code @Data} kullanılmaz; çünkü {@code @Data}'nın ürettiği
 * equals/hashCode/toString metotları lazy ilişkileri tetikleyip performans sorunlarına
 * ve sonsuz döngülere yol açabilir. Yalnızca {@code @Getter}/{@code @Setter} kullanılır.
 */
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    /** Giriş için kullanılan e-posta; servis katmanında küçük harfe çevrilerek kaydedilir. */
    @Column(nullable = false, unique = true, length = 150)
    private String email;

    /** BCrypt ile hash'lenmiş şifre. Düz metin şifre asla saklanmaz. */
    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Column(length = 100)
    private String title;

    /** Adayın profil CV'sinden çıkarılan metin (ilan önerileri için). */
    @Column(name = "profile_cv_text", columnDefinition = "text")
    private String profileCvText;

    /** Profil CV'sinin orijinal PDF dosyasının depolama anahtarı. */
    @Column(name = "profile_cv_file_key", length = 100)
    private String profileCvFileKey;

    /** Profil CV'sinin 768 boyutlu embedding vektörü (pgvector). */
    @JdbcTypeCode(SqlTypes.VECTOR)
    @Array(length = VectorUtils.DIMENSIONS)
    @Column(name = "profile_embedding")
    private float[] profileEmbedding;

    /** KVKK aydınlatma metni + yurt dışı aktarım açık rızasının verildiği an (zorunlu). */
    @Column(name = "kvkk_consent_at", nullable = false)
    private Instant kvkkConsentAt;

    /** Adayın diğer ilanlar için yetenek havuzunda taranmaya izin verip vermediği (isteğe bağlı). */
    @Column(name = "talent_pool_consent", nullable = false)
    private boolean talentPoolConsent = false;

    @Column(name = "talent_pool_consent_at")
    private Instant talentPoolConsentAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // equals/hashCode yalnızca id üzerinden: Hibernate proxy'leriyle güvenli çalışır.
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof User other)) {
            return false;
        }
        return id != null && id.equals(other.getId());
    }

    // Sabit hashCode: entity kaydedilip id aldığında HashSet içindeki konumu değişmez.
    @Override
    public int hashCode() {
        return User.class.hashCode();
    }
}
