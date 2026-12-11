package com.example.aihire.service;

import com.example.aihire.dto.request.LoginRequest;
import com.example.aihire.dto.request.RegisterRequest;
import com.example.aihire.dto.response.AuthResponse;
import com.example.aihire.entity.User;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.DuplicateResourceException;
import com.example.aihire.mapper.UserMapper;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.security.CustomUserDetailsService;
import com.example.aihire.security.JwtService;
import com.example.aihire.security.UserPrincipal;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Kayıt ve giriş (Bölüm 8, Kimlik).
 * <ul>
 *   <li>E-posta küçük harfe normalize edilir; aynı adresle ikinci hesap açılamaz (409).</li>
 *   <li>KVKK açık rızası zorunludur (DTO doğrular) ve zamanı kaydedilir.</li>
 *   <li>Yetenek havuzu rızası yalnızca adaylar için anlamlıdır; İK hesaplarında daima false.</li>
 *   <li>Giriş Spring Security'nin {@link AuthenticationManager}'ı ile yapılır (BCrypt karşılaştırması ve
 *       olmayan kullanıcıda da sabit süreli kontrol orada).</li>
 * </ul>
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final Clock clock;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService,
                       UserMapper userMapper, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.userMapper = userMapper;
        this.clock = clock;
    }

    /** Yeni hesap açar ve doğrudan oturum açılmış gibi token döner. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = CustomUserDetailsService.normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("Bu e-posta adresiyle kayıtlı bir hesap zaten var.");
        }
        Instant now = clock.instant();
        User user = new User();
        user.setFullName(request.fullName().strip());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(request.role());
        user.setTitle(blankToNull(request.title()));
        user.setKvkkConsentAt(now);
        boolean poolConsent = request.role() == UserRole.CANDIDATE && request.talentPoolConsent();
        user.setTalentPoolConsent(poolConsent);
        user.setTalentPoolConsentAt(poolConsent ? now : null);
        try {
            // flush: eşzamanlı aynı e-postalı kayıtta unique ihlali burada yakalanıp 409'a çevrilsin
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateResourceException("Bu e-posta adresiyle kayıtlı bir hesap zaten var.");
        }
        return authResponse(user);
    }

    /**
     * E-posta ve şifreyi doğrular. Hatalı bilgide {@link BadCredentialsException} (401, hangi alanın yanlış
     * olduğu söylenmez).
     */
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        CustomUserDetailsService.normalizeEmail(request.email()), request.password()));
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        // Kimlik doğrulama ile bu satır arasında hesap silinmiş olabilir
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> new BadCredentialsException("Kullanıcı bulunamadı"));
        return authResponse(user);
    }

    private AuthResponse authResponse(User user) {
        UserPrincipal principal = new UserPrincipal(user.getId(), user.getEmail(), user.getPassword(), user.getRole());
        JwtService.IssuedToken token = jwtService.issue(principal);
        return AuthResponse.bearer(token.token(), token.expiresAt(), userMapper.toResponse(user));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
