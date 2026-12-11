package com.example.aihire.repository.projection;

/**
 * Yetenek havuzu aramasının bir satırı: aday başına en yakın başvuru.
 */
public interface TalentPoolMatch {

    /** Eşleşen adayın kullanıcı id'si. */
    Long getCandidateId();

    /** Adayın ilana en yakın CV'sini içeren başvurunun id'si. */
    Long getApplicationId();

    /** Kosinüs benzerliği (0..1 aralığında, yüksek = daha uygun). */
    Double getSimilarity();
}
