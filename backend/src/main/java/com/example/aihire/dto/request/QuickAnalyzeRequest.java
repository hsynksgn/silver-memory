package com.example.aihire.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * POST /api/applications/quick-analyze isteğinin metin kısmı.
 * Multipart istekte PDF dosyası ayrı bir "file" parçası olarak gelir; burada yalnızca ilan metni doğrulanır.
 *
 * @param jobText başka bir siteden kopyalanan ilan metni (en fazla 10.000 karakter)
 */
public record QuickAnalyzeRequest(
        @NotBlank(message = "İlan metni boş olamaz")
        @Size(max = 10000, message = "İlan metni en fazla 10.000 karakter olabilir")
        String jobText
) {
}
