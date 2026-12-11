package com.example.aihire.dto.response;

import com.example.aihire.enums.UserRole;

import java.time.Instant;

/**
 * Kullanıcının dışarıya gösterilen bilgileri.
 * Şifre hash'i, CV metni ve vektör gibi alanlar bilerek dahil EDİLMEZ.
 *
 * @param hasProfileCv      adayın profil CV'si yüklü mü (ilan önerileri için gerekli)
 * @param talentPoolConsent yetenek havuzu rızası
 */
public record UserResponse(
        Long id,
        String fullName,
        String email,
        UserRole role,
        String title,
        boolean hasProfileCv,
        boolean talentPoolConsent,
        Instant createdAt
) {
}
