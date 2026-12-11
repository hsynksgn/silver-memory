package com.example.aihire.support;

import com.example.aihire.entity.Application;
import com.example.aihire.entity.JobPosting;
import com.example.aihire.entity.User;
import com.example.aihire.enums.ApplicationSource;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.UserRole;
import com.example.aihire.util.VectorUtils;

import java.time.Instant;
import java.util.List;

/**
 * Testlerde kullanılan örnek nesneleri üreten yardımcı sınıf.
 * Her metot kaydedilmemiş (id'siz) yeni bir nesne döner.
 */
public final class TestData {

    private TestData() {
    }

    /** Verilen e-posta ve rolle bir kullanıcı oluşturur. */
    public static User user(String email, UserRole role) {
        User user = new User();
        user.setFullName("Test " + role.name());
        user.setEmail(email);
        user.setPassword("$2a$10$abcdefghijklmnopqrstuv"); // gerçek bir BCrypt hash'i gerekmez
        user.setRole(role);
        user.setKvkkConsentAt(Instant.now());
        return user;
    }

    /** Yetenek havuzu rızası vermiş bir aday oluşturur. */
    public static User candidateWithPoolConsent(String email) {
        User user = user(email, UserRole.CANDIDATE);
        user.setTalentPoolConsent(true);
        user.setTalentPoolConsentAt(Instant.now());
        return user;
    }

    /** Verilen İK'ya ait, verilen vektöre sahip aktif bir ilan oluşturur. */
    public static JobPosting job(User recruiter, String title, float[] embedding) {
        JobPosting job = new JobPosting();
        job.setRecruiter(recruiter);
        job.setTitle(title);
        job.setCompanyName("Örnek A.Ş.");
        job.setDescription("Backend geliştirici arıyoruz.");
        job.setRequiredSkills(List.of("Java", "Spring Boot", "PostgreSQL"));
        job.setMinExperienceYears(2);
        job.setEmbedding(embedding);
        return job;
    }

    /** Adayın kendi başvurusunu (SELF_APPLIED) oluşturur. */
    public static Application selfApplication(JobPosting job, User candidate, String cvHash, float[] embedding) {
        Application app = baseApplication(job, cvHash, embedding);
        app.setSource(ApplicationSource.SELF_APPLIED);
        app.setCandidate(candidate);
        app.setCandidateFullName(candidate.getFullName());
        app.setCandidateEmail(candidate.getEmail());
        return app;
    }

    /** İK'nın toplu yüklediği, hesabı olmayan aday başvurusunu (RECRUITER_UPLOAD) oluşturur. */
    public static Application recruiterUpload(JobPosting job, String cvHash, float[] embedding) {
        Application app = baseApplication(job, cvHash, embedding);
        app.setSource(ApplicationSource.RECRUITER_UPLOAD);
        app.setCandidateFullName("CV'den Çıkarılan Ad");
        return app;
    }

    private static Application baseApplication(JobPosting job, String cvHash, float[] embedding) {
        Application app = new Application();
        app.setJob(job);
        app.setCvFileKey("cv-" + cvHash.substring(0, 8) + ".pdf");
        app.setCvHash(cvHash);
        app.setCvRawText("Örnek CV metni");
        app.setCvEmbedding(embedding);
        app.setStatus(ApplicationStatus.ANALYZED);
        return app;
    }

    /** 64 karakterlik sahte bir SHA-256 hex özeti üretir (her karakter aynı). */
    public static String hash(char c) {
        return String.valueOf(c).repeat(64);
    }

    /**
     * Yalnızca bir ekseninde 1 olan birim vektör üretir.
     * Farklı eksenlerdeki vektörlerin kosinüs benzerliği 0'dır.
     */
    public static float[] axis(int index) {
        float[] v = new float[VectorUtils.DIMENSIONS];
        v[index] = 1f;
        return v;
    }

    /**
     * İki eksenin karışımı olan normalize vektör üretir.
     * weightA büyüdükçe vektör a eksenine yaklaşır (benzerlik artar).
     */
    public static float[] mix(int a, int b, float weightA) {
        float[] v = new float[VectorUtils.DIMENSIONS];
        v[a] = weightA;
        v[b] = 1f - weightA;
        return VectorUtils.normalize(v);
    }
}
