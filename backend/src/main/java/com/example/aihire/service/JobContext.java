package com.example.aihire.service;

import com.example.aihire.entity.JobPosting;

import java.util.List;

/**
 * Analiz ve mülakat istemlerinde kullanılan ilan bilgisi.
 * <p>
 * Kayıtlı ilandan ({@link #from(JobPosting)}) veya hızlı analizde kullanıcının yapıştırdığı serbest
 * metinden ({@link #fromText(String)}) oluşturulur; servisler entity'ye bağımlı kalmaz.
 *
 * @param title              pozisyon başlığı (serbest metinde boş)
 * @param companyName        şirket adı (serbest metinde boş)
 * @param description        ilan açıklaması veya yapıştırılan metnin tamamı
 * @param requiredSkills     aranan yetkinlikler (serbest metinde boş liste)
 * @param minExperienceYears minimum deneyim yılı (serbest metinde null)
 */
public record JobContext(
        String title,
        String companyName,
        String description,
        List<String> requiredSkills,
        Integer minExperienceYears
) {

    public JobContext {
        requiredSkills = requiredSkills == null ? List.of() : List.copyOf(requiredSkills);
    }

    public static JobContext from(JobPosting job) {
        return new JobContext(job.getTitle(), job.getCompanyName(), job.getDescription(),
                job.getRequiredSkills(), job.getMinExperienceYears());
    }

    /** Hızlı analiz: kariyer sitesinden kopyalanan ilan metni. */
    public static JobContext fromText(String jobText) {
        return new JobContext("", "", jobText, List.of(), null);
    }

    /** Yapılandırılmış alanları olan (kayıtlı) bir ilan mı? */
    public boolean structured() {
        return !requiredSkills.isEmpty() || (title != null && !title.isBlank());
    }
}
