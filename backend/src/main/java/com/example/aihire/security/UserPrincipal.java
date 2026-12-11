package com.example.aihire.security;

import com.example.aihire.enums.UserRole;
import com.example.aihire.repository.projection.UserAuthView;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * Oturum açmış kullanıcının güvenlik bağlamındaki temsili.
 * <p>
 * Controller'larda {@code @AuthenticationPrincipal UserPrincipal user} ile alınır ve
 * sahiplik kontrollerinde ({@link OwnershipGuard}) {@link #id()} kullanılır.
 * Rol, Spring Security'de {@code ROLE_} önekiyle yetki olur: {@code hasRole('RECRUITER')}.
 *
 * @param id       kullanıcı id'si
 * @param email    giriş e-postası (küçük harf)
 * @param password BCrypt hash'i; yalnızca giriş sırasında şifre karşılaştırması için gerekir
 * @param role     kullanıcı rolü
 */
public record UserPrincipal(Long id, String email, String password, UserRole role) implements UserDetails {

    public static UserPrincipal from(UserAuthView view) {
        return new UserPrincipal(view.getId(), view.getEmail(), view.getPassword(), view.getRole());
    }

    public boolean isCandidate() {
        return role == UserRole.CANDIDATE;
    }

    public boolean isRecruiter() {
        return role == UserRole.RECRUITER;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    /** Spring Security'deki "kullanıcı adı" e-postadır. */
    @Override
    public String getUsername() {
        return email;
    }

    /** Şifre hash'i ve e-posta (kişisel veri) loglara düşmesin diye toString yalnızca id ve rolü içerir. */
    @Override
    public String toString() {
        return "UserPrincipal[id=" + id + ", role=" + role + "]";
    }
}
