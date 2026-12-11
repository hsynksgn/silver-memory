package com.example.aihire.repository.projection;

import com.example.aihire.enums.UserRole;

/**
 * Kimlik doğrulama için gereken minimum kullanıcı bilgisi.
 * <p>
 * JWT filtresi her istekte kullanıcıyı yükler; tüm entity yerine bu projeksiyon kullanıldığı için
 * CV metni ve 768 boyutlu vektör gibi büyük kolonlar okunmaz (yalnızca 4 kolon seçilir).
 */
public interface UserAuthView {

    Long getId();

    String getEmail();

    /** BCrypt hash'i. */
    String getPassword();

    UserRole getRole();
}
