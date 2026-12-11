package com.example.aihire.dto;

import com.example.aihire.dto.request.CreateJobRequest;
import com.example.aihire.dto.request.RegisterRequest;
import com.example.aihire.dto.request.SubmitAnswerRequest;
import com.example.aihire.dto.request.UpdateApplicationStatusRequest;
import com.example.aihire.enums.ApplicationStatus;
import com.example.aihire.enums.UserRole;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Request DTO'larındaki Bean Validation kurallarının testleri (Spring gerektirmez).
 */
class RequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    /** Hatalı alanların adlarını döner (örn. ["email", "password"]). */
    private static <T> List<String> invalidFields(T object) {
        Set<ConstraintViolation<T>> violations = validator.validate(object);
        return violations.stream().map(v -> v.getPropertyPath().toString()).sorted().toList();
    }

    // =====================================================================
    @Nested
    @DisplayName("RegisterRequest")
    class Register {

        private RegisterRequest valid() {
            return new RegisterRequest("Ayşe Yılmaz", "ayse@ornek.com", "Sifre123", UserRole.CANDIDATE, null, true, false);
        }

        @Test
        @DisplayName("Geçerli istek hata üretmez (Türkçe karakterli şifre dahil)")
        void validRequest() {
            assertThat(invalidFields(valid())).isEmpty();
            assertThat(invalidFields(new RegisterRequest("Ali", "ali@ornek.com", "şifreÇ12", UserRole.RECRUITER, "İK", true, false)))
                    .isEmpty();
        }

        @Test
        @DisplayName("KVKK onayı verilmeden kayıt olunamaz")
        void kvkkConsentRequired() {
            RegisterRequest r = new RegisterRequest("Ayşe", "ayse@ornek.com", "Sifre123", UserRole.CANDIDATE, null, false, false);
            assertThat(invalidFields(r)).containsExactly("kvkkConsent");
        }

        @Test
        @DisplayName("Şifre: rakamsız, harfsiz, kısa ve 72 karakterden uzun olanlar reddedilir")
        void passwordRules() {
            assertThat(invalidFields(withPassword("SadeceHarf"))).containsExactly("password");
            assertThat(invalidFields(withPassword("12345678"))).containsExactly("password");
            assertThat(invalidFields(withPassword("Ab1"))).containsExactly("password");
            assertThat(invalidFields(withPassword("a1" + "x".repeat(71)))).containsExactly("password");
        }

        @Test
        @DisplayName("Geçersiz e-posta ve eksik rol reddedilir")
        void emailAndRole() {
            RegisterRequest r = new RegisterRequest("Ayşe", "gecersiz-eposta", "Sifre123", null, null, true, false);
            assertThat(invalidFields(r)).containsExactly("email", "role");
        }

        private RegisterRequest withPassword(String password) {
            return new RegisterRequest("Ayşe", "ayse@ornek.com", password, UserRole.CANDIDATE, null, true, false);
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("CreateJobRequest")
    class CreateJob {

        @Test
        @DisplayName("Geçerli ilan hata üretmez")
        void validRequest() {
            assertThat(invalidFields(job(List.of("Java", "Docker"), 3))).isEmpty();
        }

        @Test
        @DisplayName("Yetkinlik listesi boş olamaz, 30'dan fazla olamaz, elemanları boş olamaz")
        void skillRules() {
            assertThat(invalidFields(job(List.of(), 3))).containsExactly("requiredSkills");
            assertThat(invalidFields(job(Collections.nCopies(31, "Java"), 3))).containsExactly("requiredSkills");
            assertThat(invalidFields(job(List.of("Java", " "), 3))).containsExactly("requiredSkills[1].<list element>");
        }

        @Test
        @DisplayName("Deneyim yılı 0-40 aralığında olmalı ve zorunludur")
        void experienceRules() {
            assertThat(invalidFields(job(List.of("Java"), 41))).containsExactly("minExperienceYears");
            assertThat(invalidFields(job(List.of("Java"), -1))).containsExactly("minExperienceYears");
            assertThat(invalidFields(job(List.of("Java"), null))).containsExactly("minExperienceYears");
        }

        private CreateJobRequest job(List<String> skills, Integer years) {
            return new CreateJobRequest("Backend Developer", "Örnek A.Ş.", "Açıklama", skills, years);
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("UpdateApplicationStatusRequest")
    class UpdateStatus {

        @Test
        @DisplayName("Yalnızca SHORTLISTED ve REJECTED kabul edilir")
        void onlyDecisionStatuses() {
            assertThat(invalidFields(new UpdateApplicationStatusRequest(ApplicationStatus.SHORTLISTED))).isEmpty();
            assertThat(invalidFields(new UpdateApplicationStatusRequest(ApplicationStatus.REJECTED))).isEmpty();
            assertThat(invalidFields(new UpdateApplicationStatusRequest(ApplicationStatus.ANALYZED)))
                    .containsExactly("decisionStatus");
            assertThat(invalidFields(new UpdateApplicationStatusRequest(ApplicationStatus.WITHDRAWN)))
                    .containsExactly("decisionStatus");
        }

        @Test
        @DisplayName("Durum boşsa yalnızca bir hata (status) üretilir")
        void nullStatusProducesSingleError() {
            assertThat(invalidFields(new UpdateApplicationStatusRequest(null))).containsExactly("status");
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("SubmitAnswerRequest")
    class SubmitAnswer {

        @Test
        @DisplayName("Geçerli cevap hata üretmez; süre opsiyoneldir")
        void validRequest() {
            assertThat(invalidFields(new SubmitAnswerRequest(1, "Cevabım", 120))).isEmpty();
            assertThat(invalidFields(new SubmitAnswerRequest(5, "Cevabım", null))).isEmpty();
        }

        @Test
        @DisplayName("Tur numarası 1-5 dışında, boş veya 5000 karakteri aşan cevap reddedilir")
        void invalidValues() {
            assertThat(invalidFields(new SubmitAnswerRequest(6, "Cevap", null))).containsExactly("turnNumber");
            assertThat(invalidFields(new SubmitAnswerRequest(0, "Cevap", null))).containsExactly("turnNumber");
            assertThat(invalidFields(new SubmitAnswerRequest(1, "   ", null))).containsExactly("answer");
            assertThat(invalidFields(new SubmitAnswerRequest(1, "a".repeat(5001), null))).containsExactly("answer");
            assertThat(invalidFields(new SubmitAnswerRequest(1, "Cevap", -5))).containsExactly("timeSpentSeconds");
        }
    }
}
