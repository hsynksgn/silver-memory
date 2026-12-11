package com.example.aihire.service;

import com.example.aihire.dto.request.LoginRequest;
import com.example.aihire.dto.request.RegisterRequest;
import com.example.aihire.dto.response.AuthResponse;
import com.example.aihire.entity.User;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.DuplicateResourceException;
import com.example.aihire.security.JwtService;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.BadCredentialsException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kayıt ve giriş: e-posta normalizasyonu, şifre hash'i, rıza kuralları ve token.
 */
class AuthServiceIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private AuthService authService;
    @Autowired
    private JwtService jwtService;

    @Test
    @DisplayName("Aday kaydı: e-posta küçük harfe çevrilir, şifre hash'lenir, rızalar zamanıyla kaydedilir, token döner")
    void registerCandidate() {
        AuthResponse response = authService.register(request("  Ayse@Example.COM ", UserRole.CANDIDATE, true));

        User user = userRepository.findByEmail("ayse@example.com").orElseThrow();
        assertThat(user.getPassword()).startsWith("$2").isNotEqualTo("gizli1234");
        assertThat(user.getKvkkConsentAt()).isNotNull();
        assertThat(user.isTalentPoolConsent()).isTrue();
        assertThat(user.getTalentPoolConsentAt()).isNotNull();
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(jwtService.parseUserId(response.token())).contains(user.getId());
        assertThat(response.user().email()).isEqualTo("ayse@example.com");
    }

    @Test
    @DisplayName("İK hesabında yetenek havuzu rızası işaretlense de kaydedilmez")
    void recruiterHasNoPoolConsent() {
        authService.register(request("ik@example.com", UserRole.RECRUITER, true));

        User user = userRepository.findByEmail("ik@example.com").orElseThrow();
        assertThat(user.isTalentPoolConsent()).isFalse();
        assertThat(user.getTalentPoolConsentAt()).isNull();
    }

    @Test
    @DisplayName("Aynı e-posta (büyük/küçük harf farkıyla) ikinci kez kayıt olamaz → 409")
    void duplicateEmail() {
        authService.register(request("aday@example.com", UserRole.CANDIDATE, false));

        assertThatThrownBy(() -> authService.register(request("ADAY@example.com", UserRole.CANDIDATE, false)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    @DisplayName("Giriş: doğru şifre token verir; yanlış şifre ve olmayan e-posta aynı hatayı verir")
    void login() {
        authService.register(request("aday@example.com", UserRole.CANDIDATE, false));

        assertThat(authService.login(new LoginRequest("ADAY@example.com", "gizli1234")).token()).isNotBlank();
        assertThatThrownBy(() -> authService.login(new LoginRequest("aday@example.com", "yanlis1234")))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> authService.login(new LoginRequest("yok@example.com", "gizli1234")))
                .isInstanceOf(BadCredentialsException.class);
    }

    private static RegisterRequest request(String email, UserRole role, boolean poolConsent) {
        return new RegisterRequest("Ayşe Yılmaz", email, "gizli1234", role, "Backend Developer", true, poolConsent);
    }
}
