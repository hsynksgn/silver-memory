package com.example.aihire.mapper;

import com.example.aihire.dto.request.CreateJobRequest;
import com.example.aihire.dto.request.UpdateJobRequest;
import com.example.aihire.dto.response.JobPostingResponse;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * İlan isteklerini entity'ye, entity'yi API yanıtına çevirir.
 */
@Component
public class JobPostingMapper {

    /**
     * İlanı yanıta çevirir.
     * recruiterId için İK nesnesinin yalnızca id'si okunur; Hibernate lazy proxy'de
     * id'yi veritabanına gitmeden bildiği için ek sorgu oluşmaz.
     */
    public JobPostingResponse toResponse(JobPosting job) {
        return new JobPostingResponse(
                job.getId(),
                job.getTitle(),
                job.getCompanyName(),
                job.getDescription(),
                List.copyOf(job.getRequiredSkills()),
                job.getMinExperienceYears(),
                job.isActive(),
                job.getRecruiter() != null ? job.getRecruiter().getId() : null,
                job.getCreatedAt(),
                job.getUpdatedAt(),
                job.getClosedAt());
    }

    /** Yeni ilan isteğinden entity oluşturur (embedding servis katmanında ayrıca üretilir). */
    public JobPosting toEntity(CreateJobRequest request, User recruiter) {
        JobPosting job = new JobPosting();
        job.setRecruiter(recruiter);
        job.setTitle(request.title().trim());
        job.setCompanyName(request.companyName().trim());
        job.setDescription(request.description().trim());
        job.setRequiredSkills(normalizeSkills(request.requiredSkills()));
        job.setMinExperienceYears(request.minExperienceYears());
        return job;
    }

    /** Güncelleme isteğindeki değerleri mevcut entity'ye yazar (PUT: tüm alanlar değişir). */
    public void updateEntity(JobPosting job, UpdateJobRequest request) {
        job.setTitle(request.title().trim());
        job.setCompanyName(request.companyName().trim());
        job.setDescription(request.description().trim());
        job.setRequiredSkills(normalizeSkills(request.requiredSkills()));
        job.setMinExperienceYears(request.minExperienceYears());
    }

    /**
     * Yetkinlik listesini temizler: baştaki/sondaki boşluklar silinir ve büyük/küçük harf
     * farkı gözetmeden tekrar edenler çıkarılır ("Java", " java " -> "Java"). İlk yazılış ve sıra korunur.
     */
    static List<String> normalizeSkills(List<String> skills) {
        Map<String, String> unique = new LinkedHashMap<>();
        for (String skill : skills) {
            String trimmed = skill.trim();
            if (!trimmed.isEmpty()) {
                // Locale.ROOT: Türkçe "I/ı" dönüşümünün karşılaştırmayı bozmasını engeller
                unique.putIfAbsent(trimmed.toLowerCase(Locale.ROOT), trimmed);
            }
        }
        return new ArrayList<>(unique.values());
    }
}
