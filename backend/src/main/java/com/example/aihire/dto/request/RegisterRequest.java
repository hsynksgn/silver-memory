package com.example.aihire.dto.request;

import com.example.aihire.enums.UserRole;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * POST /api/auth/register isteğinin gövdesi.
 *
 * @param fullName          ad soyad
 * @param email             giriş e-postası (servis küçük harfe çevirir)
 * @param password          en az 8 karakter, en az bir harf ve bir rakam.
 *                          En fazla 72 karakter: BCrypt yalnızca ilk 72 baytı dikkate alır.
 * @param role              CANDIDATE veya RECRUITER
 * @param title             unvan (opsiyonel, örn. "Backend Developer")
 * @param kvkkConsent       KVKK aydınlatma metni ve açık rıza onayı; true olmak ZORUNDADIR
 * @param talentPoolConsent yetenek havuzu rızası (isteğe bağlı; yalnızca adaylar için anlamlıdır)
 */
public record RegisterRequest(
        @NotBlank(message = "Ad soyad boş olamaz")
        @Size(max = 100, message = "Ad soyad en fazla 100 karakter olabilir")
        String fullName,

        @NotBlank(message = "E-posta boş olamaz")
        @Email(message = "Geçerli bir e-posta adresi girin")
        @Size(max = 150, message = "E-posta en fazla 150 karakter olabilir")
        String email,

        @NotBlank(message = "Şifre boş olamaz")
        @Size(min = 8, max = 72, message = "Şifre 8-72 karakter arasında olmalıdır")
        @Pattern(regexp = "^(?=.*\\p{L})(?=.*\\d).+$", message = "Şifre en az bir harf ve bir rakam içermelidir")
        String password,

        @NotNull(message = "Rol seçilmelidir")
        UserRole role,

        @Size(max = 100, message = "Unvan en fazla 100 karakter olabilir")
        String title,

        @AssertTrue(message = "KVKK aydınlatma metni ve açık rıza onaylanmadan kayıt olunamaz")
        boolean kvkkConsent,

        boolean talentPoolConsent
) {
}
