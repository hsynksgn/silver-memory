package com.example.aihire.dto.response;

import java.time.Instant;

/**
 * Kayıt ve giriş sonrası dönen yanıt.
 *
 * @param token     JWT; istemci sonraki isteklerde "Authorization: Bearer {token}" header'ıyla gönderir
 * @param tokenType her zaman "Bearer"
 * @param expiresAt token'ın geçerliliğinin bittiği an
 * @param user      giriş yapan kullanıcı
 */
public record AuthResponse(
        String token,
        String tokenType,
        Instant expiresAt,
        UserResponse user
) {

    /** tokenType'ı "Bearer" olarak sabitleyen kısa yol. */
    public static AuthResponse bearer(String token, Instant expiresAt, UserResponse user) {
        return new AuthResponse(token, "Bearer", expiresAt, user);
    }
}
