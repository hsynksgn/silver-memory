package com.example.aihire.security;

import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.UserRepository;
import com.example.aihire.repository.projection.UserAuthView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * CustomUserDetailsService birim testleri.
 */
class CustomUserDetailsServiceTest {

    private final UserRepository repository = mock(UserRepository.class);
    private final CustomUserDetailsService service = new CustomUserDetailsService(repository);

    @Test
    @DisplayName("E-posta küçük harfe ve boşluksuz hale getirilerek aranır; rol yetkiye çevrilir")
    void loadsByNormalizedEmail() {
        when(repository.findAuthByEmail("ik@firma.com")).thenReturn(Optional.of(view(5L, "ik@firma.com", UserRole.RECRUITER)));

        UserPrincipal principal = service.loadUserByUsername("  IK@Firma.com ");

        assertThat(principal.id()).isEqualTo(5L);
        assertThat(principal.getAuthorities()).extracting("authority").containsExactly("ROLE_RECRUITER");
    }

    @Test
    @DisplayName("Kullanıcı yoksa UsernameNotFoundException; mesajda e-posta yer almaz")
    void notFound() {
        when(repository.findAuthByEmail("yok@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.loadUserByUsername("yok@test.com"))
                .isInstanceOf(UsernameNotFoundException.class)
                .message().doesNotContain("yok@test.com");
    }

    @Test
    @DisplayName("Id ile yükleme: silinmiş kullanıcı veya null id boş döner")
    void loadById() {
        when(repository.findAuthById(3L)).thenReturn(Optional.of(view(3L, "a@test.com", UserRole.CANDIDATE)));
        when(repository.findAuthById(4L)).thenReturn(Optional.empty());

        assertThat(service.loadUserById(3L)).map(UserPrincipal::role).contains(UserRole.CANDIDATE);
        assertThat(service.loadUserById(4L)).isEmpty();
        assertThat(service.loadUserById(null)).isEmpty();
    }

    @Test
    @DisplayName("UserPrincipal.toString şifre hash'ini ve e-postayı içermez")
    void principalToStringIsSafe() {
        UserPrincipal principal = new UserPrincipal(1L, "gizli@test.com", "$2a$10$hash", UserRole.CANDIDATE);

        assertThat(principal.toString()).doesNotContain("gizli@test.com").doesNotContain("$2a$10$hash");
    }

    static UserAuthView view(Long id, String email, UserRole role) {
        return new UserAuthView() {
            public Long getId() { return id; }
            public String getEmail() { return email; }
            public String getPassword() { return "$2a$10$hash"; }
            public UserRole getRole() { return role; }
        };
    }
}
