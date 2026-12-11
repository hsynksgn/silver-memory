package com.example.aihire.service;

import com.example.aihire.dto.response.RecommendedJobResponse;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.UserRole;
import com.example.aihire.exception.AccessDeniedBusinessException;
import com.example.aihire.exception.BusinessRuleException;
import com.example.aihire.support.AbstractServiceIntegrationTest;
import com.example.aihire.support.TestPdfs;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Profil CV'si ve semantik ilan önerileri (mock embedding: ortak kelime → yakın vektör).
 */
class UserServiceIntegrationTest extends AbstractServiceIntegrationTest {

    @Autowired
    private UserService service;
    @Autowired
    private JobEmbeddingService jobEmbeddingService;

    @Test
    @DisplayName("Profil CV'si yoksa öneri 422; yüklenince en benzer aktif ilan ilk sırada gelir, kapalı ilan gelmez")
    void recommendations() {
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);
        User candidate = saveUser("aday@example.com", UserRole.CANDIDATE, false);
        JobPosting java = saveJob(recruiter, "Java Spring Boot Backend Developer", List.of("Java", "Spring Boot", "PostgreSQL", "Docker"));
        saveJob(recruiter, "Grafik Tasarımcı", List.of("Photoshop", "Illustrator", "Figma"));
        JobPosting closed = saveJob(recruiter, "Java Developer (kapalı)", List.of("Java", "Spring Boot"));
        closed.setActive(false);
        jobPostingRepository.save(closed);
        jobEmbeddingService.backfillMissing();
        awaitAnalysisIdle();

        assertThatThrownBy(() -> service.recommendedJobs(candidate.getId())).isInstanceOf(BusinessRuleException.class);

        service.uploadProfileCv(principal(candidate), cv(TestPdfs.SAMPLE_CV));
        List<RecommendedJobResponse> recommended = service.recommendedJobs(candidate.getId());

        assertThat(recommended).hasSize(2);
        assertThat(recommended.getFirst().job().id()).isEqualTo(java.getId());
        assertThat(recommended.getFirst().similarity()).isGreaterThan(recommended.get(1).similarity());
        assertThat(service.getProfile(candidate.getId()).hasProfileCv()).isTrue();
    }

    @Test
    @DisplayName("Yeni profil CV'si eskisinin dosyasını siler; İK profil CV'si yükleyemez")
    void replaceProfileCv() {
        User candidate = saveUser("aday@example.com", UserRole.CANDIDATE, false);
        User recruiter = saveUser("ik@example.com", UserRole.RECRUITER, false);

        service.uploadProfileCv(principal(candidate), cv(TestPdfs.SAMPLE_CV + "\nilk"));
        long afterFirst = storedFileCount();
        service.uploadProfileCv(principal(candidate), cv(TestPdfs.SAMPLE_CV + "\nikinci"));

        assertThat(storedFileCount()).isEqualTo(afterFirst);
        assertThat(userRepository.findById(candidate.getId()).orElseThrow().getProfileCvText()).contains("ikinci");
        assertThatThrownBy(() -> service.uploadProfileCv(principal(recruiter), cv(TestPdfs.SAMPLE_CV)))
                .isInstanceOf(AccessDeniedBusinessException.class);
    }

    private static MockMultipartFile cv(String text) {
        return new MockMultipartFile("file", "cv.pdf", "application/pdf", TestPdfs.pdf(1, text));
    }
}
