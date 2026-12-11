package com.example.aihire.dto.response;

/**
 * Adaya önerilen ilan ve benzerlik oranı.
 *
 * @param job        ilan bilgisi
 * @param similarity kosinüs benzerliği (0..1); arayüzde yüzde olarak gösterilebilir
 */
public record RecommendedJobResponse(
        JobPostingResponse job,
        double similarity
) {
}
