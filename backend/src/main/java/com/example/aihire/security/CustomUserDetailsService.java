package com.example.aihire.security;

import com.example.aihire.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

/**
 * Kullanıcıları veritabanından yükler.
 * <ul>
 *   <li>{@link #loadUserByUsername(String)}: giriş sırasında (e-posta + şifre) Spring Security kullanır.</li>
 *   <li>{@link #loadUserById(Long)}: JWT filtresi her istekte token'daki kullanıcının hâlâ var olduğunu
 *       ve güncel rolünü kontrol eder (hesap silindiyse token artık işe yaramaz).</li>
 * </ul>
 * Her iki sorgu da yalnızca 4 kolonu okuyan {@code UserAuthView} projeksiyonunu kullanır.
 */
@Service
@Transactional(readOnly = true)
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * @param email büyük/küçük harf ve baştaki/sondaki boşluk fark etmez (kayıtta küçük harfe çevrilir)
     * @throws UsernameNotFoundException kullanıcı yoksa; mesajda e-posta yer almaz
     */
    @Override
    public UserPrincipal loadUserByUsername(String email) {
        return userRepository.findAuthByEmail(normalizeEmail(email))
                .map(UserPrincipal::from)
                .orElseThrow(() -> new UsernameNotFoundException("Kullanıcı bulunamadı"));
    }

    public Optional<UserPrincipal> loadUserById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return userRepository.findAuthById(id).map(UserPrincipal::from);
    }

    /** E-postayı kayıt ve girişte aynı biçime getirir: baş/son boşluklar silinir, küçük harfe çevrilir. */
    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
