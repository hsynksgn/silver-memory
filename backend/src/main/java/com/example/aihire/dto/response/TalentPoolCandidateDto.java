package com.example.aihire.dto.response;

/**
 * Yetenek havuzu aramasında bulunan aday.
 *
 * @param candidateId   adayın kullanıcı id'si
 * @param applicationId adayın ilana en yakın CV'sini içeren başvuru (detay için)
 * @param fullName      ad soyad
 * @param title         unvan
 * @param similarity    kosinüs benzerliği (0..1)
 */
public record TalentPoolCandidateDto(
        Long candidateId,
        Long applicationId,
        String fullName,
        String title,
        double similarity
) {
}
