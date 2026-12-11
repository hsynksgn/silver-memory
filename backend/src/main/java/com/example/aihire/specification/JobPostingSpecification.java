package com.example.aihire.specification;

import com.example.aihire.dto.request.JobSearchCriteria;
import com.example.aihire.entity.JobPosting;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import org.hibernate.query.criteria.JpaExpression;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Herkese açık ilan araması için dinamik filtreler (Bölüm 8: başlık, şirket, yetkinlik, maksimum deneyim).
 * Her zaman yalnızca aktif ilanlar döner.
 */
public final class JobPostingSpecification {

    private JobPostingSpecification() {
    }

    /** Verilen kriterlerden aktif ilan araması oluşturur; boş kriterler atlanır. */
    public static Specification<JobPosting> publicSearch(JobSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isTrue(root.get("active")));
            if (criteria == null) {
                return cb.and(predicates.toArray(Predicate[]::new));
            }
            if (LikePatterns.hasText(criteria.title())) {
                predicates.add(cb.like(cb.lower(root.get("title")), LikePatterns.contains(criteria.title()), LikePatterns.ESCAPE));
            }
            if (LikePatterns.hasText(criteria.company())) {
                predicates.add(cb.like(cb.lower(root.get("companyName")), LikePatterns.contains(criteria.company()), LikePatterns.ESCAPE));
            }
            if (LikePatterns.hasText(criteria.skill())) {
                // jsonb dizinin metin hâli ["Java", "Spring Boot"] gibidir; tırnaklı arama ("java") tam eleman
                // eşleşmesi sağlar: "Java" araması "JavaScript"i getirmez.
                String pattern = "%\"" + LikePatterns.escape(LikePatterns.lower(criteria.skill())) + "\"%";
                // JPA'nın as() metodu burada SQL'e cast üretmez (jsonb → lower() hatası); Hibernate'in cast'i
                // açık bir CAST(... AS varchar) üretir.
                Expression<String> skillsText = ((JpaExpression<?>) root.get("requiredSkills")).cast(String.class);
                predicates.add(cb.like(cb.lower(skillsText), pattern, LikePatterns.ESCAPE));
            }
            if (criteria.maxExperience() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("minExperienceYears"), criteria.maxExperience()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
