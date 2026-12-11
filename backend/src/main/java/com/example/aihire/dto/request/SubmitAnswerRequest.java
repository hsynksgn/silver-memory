package com.example.aihire.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * POST /api/interviews/{sessionId}/answer isteğinin gövdesi.
 *
 * @param turnNumber       cevaplanan turun numarası; oturumun mevcut turuyla eşleşmezse 409 döner
 *                         (çift tıklama / tekrar gönderim koruması)
 * @param answer           adayın cevabı (en fazla 5000 karakter)
 * @param timeSpentSeconds cevaba harcanan süre (opsiyonel, rapor amaçlı; en fazla 24 saat)
 */
public record SubmitAnswerRequest(
        @NotNull(message = "Tur numarası zorunludur")
        @Min(value = 1, message = "Tur numarası 1-5 arasında olmalıdır")
        @Max(value = 5, message = "Tur numarası 1-5 arasında olmalıdır")
        Integer turnNumber,

        @NotBlank(message = "Cevap boş olamaz")
        @Size(max = 5000, message = "Cevap en fazla 5000 karakter olabilir")
        String answer,

        @Min(value = 0, message = "Süre negatif olamaz")
        @Max(value = 86400, message = "Süre en fazla 86400 saniye olabilir")
        Integer timeSpentSeconds
) {
}
