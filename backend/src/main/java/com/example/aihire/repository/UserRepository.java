package com.example.aihire.repository;

import com.example.aihire.entity.User;
import com.example.aihire.repository.projection.UserAuthView;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Kullanıcı (users) tablosu için veri erişimi.
 * <p>
 * Spring Data JPA, metot adlarından SQL'i otomatik üretir
 * (örn. {@code findByEmail} -> {@code SELECT ... WHERE email = ?}).
 */
public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * E-postaya göre kullanıcıyı bulur. E-posta kayıtta küçük harfe çevrildiği için
     * çağıran tarafın da küçük harfe çevrilmiş değer göndermesi gerekir.
     */
    Optional<User> findByEmail(String email);

    /** Kayıt sırasında e-postanın daha önce kullanılıp kullanılmadığını kontrol eder. */
    boolean existsByEmail(String email);

    /** Giriş için: yalnızca kimlik doğrulama kolonlarını okur (CV metni ve vektör yüklenmez). */
    Optional<UserAuthView> findAuthByEmail(String email);

    /** JWT filtresi için: token'daki kullanıcı hâlâ var mı (hesap silinmiş olabilir) ve rolü ne? */
    Optional<UserAuthView> findAuthById(Long id);
}
