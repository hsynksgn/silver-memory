package com.example.aihire.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * POST /api/jobs isteğinin gövdesi (yeni ilan).
 *
 * @param title              pozisyon başlığı
 * @param companyName        şirket adı
 * @param description        ilan açıklaması (en fazla 20.000 karakter)
 * @param requiredSkills     aranan yetkinlikler: 1-30 adet, her biri en fazla 50 karakter
 * @param minExperienceYears minimum deneyim yılı (0-40)
 */
public record CreateJobRequest(
        @NotBlank(message = "Pozisyon başlığı boş olamaz")
        @Size(max = 150, message = "Başlık en fazla 150 karakter olabilir")
        String title,

        @NotBlank(message = "Şirket adı boş olamaz")
        @Size(max = 100, message = "Şirket adı en fazla 100 karakter olabilir")
        String companyName,

        @NotBlank(message = "İlan açıklaması boş olamaz")
        @Size(max = 20000, message = "Açıklama en fazla 20.000 karakter olabilir")
        String description,

        @NotEmpty(message = "En az bir yetkinlik girilmelidir")
        @Size(max = 30, message = "En fazla 30 yetkinlik girilebilir")
        List<@NotBlank(message = "Yetkinlik boş olamaz")
             @Size(max = 50, message = "Yetkinlik en fazla 50 karakter olabilir") String> requiredSkills,

        @NotNull(message = "Minimum deneyim yılı girilmelidir")
        @Min(value = 0, message = "Deneyim yılı negatif olamaz")
        @Max(value = 40, message = "Deneyim yılı en fazla 40 olabilir")
        Integer minExperienceYears
) {
}
