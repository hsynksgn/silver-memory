package com.example.aihire.service;

import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.InterviewEvaluationResult;
import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.support.AiTestData;
import com.example.aihire.support.TestPdfs;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Mock AI testleri: sonuçlar deterministik, girdiye bağlı ve gerçek doğrulamadan geçer.
 */
class MockAiResponderTest {

    private final MockAiResponder mock = new MockAiResponder();
    private final AiResponseValidator validator = new AiResponseValidator();

    @Test
    @DisplayName("Skor gerçek yetkinlik kesişiminden hesaplanır; sonuç doğrulamadan geçer ve tekrarlanabilir")
    void analysisFromSkillOverlap() {
        AiAnalysisResult result = mock.analyze(TestPdfs.SAMPLE_CV, AiTestData.javaJob());

        // CV'de Java, Spring Boot, PostgreSQL, Docker var; Kubernetes yok → 4/5
        assertThat(result.matchScore()).isEqualTo(80);
        assertThat(result.matchedSkills()).containsExactly("Java", "Spring Boot", "PostgreSQL", "Docker");
        assertThat(result.missingSkills()).containsExactly("Kubernetes");
        assertThat(result.candidateName()).isEqualTo("Ayse Yilmaz");
        assertThatCode(() -> validator.validateAnalysis(result)).doesNotThrowAnyException();
        assertThat(mock.analyze(TestPdfs.SAMPLE_CV, AiTestData.javaJob())).isEqualTo(result);
    }

    @Test
    @DisplayName("Alakasız CV düşük skor alır; 'JavaScript' 'Java' sayılmaz")
    void unrelatedCv() {
        AiAnalysisResult result = mock.analyze("JavaScript ve React ile frontend projeleri geliştirdim.", AiTestData.javaJob());

        assertThat(result.matchScore()).isZero();
        assertThatCode(() -> validator.validateAnalysis(result)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Hızlı analiz: serbest metindeki bilinen teknolojiler aranan yetkinlik sayılır")
    void quickAnalysis() {
        AiAnalysisResult result = mock.analyze(TestPdfs.SAMPLE_CV,
                JobContext.fromText("Ekibimize Java, Kafka ve AWS bilen bir geliştirici arıyoruz."));

        assertThat(result.matchedSkills()).containsExactly("Java", "Kafka");
        assertThat(result.missingSkills()).containsExactly("AWS");
        assertThat(result.matchScore()).isEqualTo(67);
    }

    @Test
    @DisplayName("Mülakat: ayrıntılı cevap kısa cevaptan yüksek puan alır; son turda özet üretilir")
    void interview() {
        String question = mock.firstQuestion(TestPdfs.SAMPLE_CV, AiTestData.javaJob(), DifficultyLevel.MEDIUM).text();
        String detailed = "Siparis yonetim sistemi calismanizda Java yerine alternatif kullansaydik " + "ayrinti ".repeat(40);

        InterviewEvaluationResult good = mock.evaluate("cv", AiTestData.javaJob(), 1, 5, DifficultyLevel.MEDIUM, question, detailed);
        InterviewEvaluationResult poor = mock.evaluate("cv", AiTestData.javaJob(), 1, 5, DifficultyLevel.MEDIUM, question, "Bilmiyorum");
        InterviewEvaluationResult last = mock.evaluate("cv", AiTestData.javaJob(), 5, 5, DifficultyLevel.MEDIUM, question, detailed);

        assertThat(good.score()).isGreaterThan(poor.score());
        assertThat(poor.score()).isLessThan(50);
        assertThatCode(() -> validator.validateEvaluation(good, false)).doesNotThrowAnyException();
        assertThatCode(() -> validator.validateEvaluation(last, true)).doesNotThrowAnyException();
    }
}
