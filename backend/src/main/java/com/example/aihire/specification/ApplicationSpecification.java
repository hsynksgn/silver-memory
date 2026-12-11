package com.example.aihire.specification;

import com.example.aihire.dto.request.ApplicationSearchCriteria;
import com.example.aihire.entity.Application;
import com.example.aihire.entity.JobPosting;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * İK'nın başvuru listesi için dinamik filtreler (Bölüm 8: jobId, status, minScore, source).
 * <p>
 * Güvenlik: sorgu her zaman İK'nın kendi ilanlarıyla sınırlanır. Başkasının ilanının jobId'si verilse bile
 * boş sonuç döner; kaydın varlığı sızdırılmaz.
 */
public final class ApplicationSpecification {

    private ApplicationSpecification() {
    }

    /** İK'nın ilanlarındaki başvurular, verilen filtrelerle. */
    public static Specification<Application> forRecruiter(Long recruiterId, ApplicationSearchCriteria criteria) {
        return (root, query, cb) -> {
            // Liste sorgusunda ilan aynı sorguda yüklenir (her satır için ayrı sorgu = N+1 olmasın).
            // Sayfalama için çalışan COUNT sorgusunda fetch kullanılamaz; orada düz join yeterli.
            // Fetch edilen join filtrede de kullanılır; root.get("job").get("recruiter") ayrıca örtük bir
            // ikinci join üretirdi (aynı tablo iki kez birleştirilirdi).
            Join<Application, JobPosting> job = isCountQuery(query)
                    ? root.join("job")
                    : fetchJoin(root);
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(job.get("recruiter").get("id"), recruiterId));
            if (criteria != null) {
                if (criteria.jobId() != null) {
                    predicates.add(cb.equal(root.get("job").get("id"), criteria.jobId()));
                }
                if (criteria.status() != null) {
                    predicates.add(cb.equal(root.get("status"), criteria.status()));
                }
                if (criteria.minScore() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("aiMatchScore"), criteria.minScore()));
                }
                if (criteria.source() != null) {
                    predicates.add(cb.equal(root.get("source"), criteria.source()));
                }
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Sayfalama için çalışan COUNT sorgusu mu? (orada fetch kullanılamaz) */
    private static boolean isCountQuery(CriteriaQuery<?> query) {
        return query == null || query.getResultType() == Long.class || query.getResultType() == long.class;
    }

    /** Fetch, JPA API'sinde {@code Fetch} döner; Hibernate'te aynı nesne {@code Join}'dir. */
    @SuppressWarnings("unchecked")
    private static Join<Application, JobPosting> fetchJoin(Root<Application> root) {
        return (Join<Application, JobPosting>) root.<Application, JobPosting>fetch("job");
    }
}
