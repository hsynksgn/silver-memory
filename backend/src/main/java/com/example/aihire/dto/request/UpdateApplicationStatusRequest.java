package com.example.aihire.dto.request;

import com.example.aihire.enums.ApplicationStatus;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * PATCH /api/applications/{id}/status isteğinin gövdesi (İK kararı).
 * Bu uçtan yalnızca SHORTLISTED veya REJECTED gönderilebilir; diğer durumlar
 * sistem (analiz) veya aday (geri çekme) tarafından ayrı uçlarla değiştirilir.
 */
public record UpdateApplicationStatusRequest(
        @NotNull(message = "Durum zorunludur")
        ApplicationStatus status
) {

    /**
     * Nesne seviyesinde kural: durum yalnızca SHORTLISTED veya REJECTED olabilir.
     * Bean Validation, "is" ile başlayan bu metodu "decisionStatus" özelliği olarak doğrular.
     */
    @AssertTrue(message = "Durum yalnızca SHORTLISTED veya REJECTED olabilir")
    public boolean isDecisionStatus() {
        // null kontrolü @NotNull'a bırakılır; burada ikinci bir hata üretilmez
        return status == null
                || status == ApplicationStatus.SHORTLISTED
                || status == ApplicationStatus.REJECTED;
    }
}
