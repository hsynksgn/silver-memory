package com.example.aihire.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * POST /api/auth/login isteğinin gövdesi.
 * Şifrede biçim kuralı kontrol edilmez; yanlış şifre yalnızca "giriş başarısız" olarak döner.
 */
public record LoginRequest(
        @NotBlank(message = "E-posta boş olamaz")
        @Email(message = "Geçerli bir e-posta adresi girin")
        String email,

        @NotBlank(message = "Şifre boş olamaz")
        String password
) {
}
