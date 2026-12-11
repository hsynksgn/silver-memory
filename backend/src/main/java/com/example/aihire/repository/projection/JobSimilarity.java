package com.example.aihire.repository.projection;

/**
 * Semantik ilan önerisi sorgusunun bir satırı.
 * Native sorgudaki kolon takma adları ("jobId", "similarity") bu metot adlarıyla eşleşir.
 */
public interface JobSimilarity {

    /** Önerilen ilanın id'si. */
    Long getJobId();

    /** Kosinüs benzerliği: 1'e yaklaştıkça daha uygun (1 - kosinüs uzaklığı). */
    Double getSimilarity();
}
