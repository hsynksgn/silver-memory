package com.example.aihire.service;

import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.InterviewEvaluationResult;
import com.example.aihire.dto.response.InterviewQuestionResult;
import com.example.aihire.dto.response.RoadmapWeekDto;
import com.example.aihire.exception.AiResponseValidationException;
import com.example.aihire.support.AiTestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AI yanıt doğrulama testleri (Bölüm 6.2 ve 6.3).
 */
class AiResponseValidatorTest {

    private final AiResponseValidator validator = new AiResponseValidator();

    @Test
    @DisplayName("Geçerli analiz kabul edilir")
    void validAnalysis() {
        assertThatCode(() -> validator.validateAnalysis(AiTestData.validAnalysis(70))).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Skor aralık dışı, eksik/fazla hafta, yanlış hafta numarası, 3'ten farklı soru reddedilir")
    void invalidAnalysis() {
        AiAnalysisResult ok = AiTestData.validAnalysis(70);
        List<RoadmapWeekDto> weeks = ok.careerRoadmap();

        assertInvalid(copy(ok, 101, weeks, ok.projectVerificationQuestions(), ok.strengths()), "0-100");
        assertInvalid(copy(ok, 70, weeks.subList(0, 3), ok.projectVerificationQuestions(), ok.strengths()), "4 hafta");
        assertInvalid(copy(ok, 70, List.of(weeks.get(0), weeks.get(1), weeks.get(2), weeks.get(2)),
                ok.projectVerificationQuestions(), ok.strengths()), "1, 2, 3, 4");
        assertInvalid(copy(ok, 70, weeks, List.of("Tek soru?"), ok.strengths()), "projectVerificationQuestions");
        assertInvalid(copy(ok, 70, weeks, ok.projectVerificationQuestions(), List.of("Tek güçlü yön")), "strengths");
        assertInvalid(copy(ok, 70, weeks, List.of("S1?", " ", "S3?"), ok.strengths()), "boş eleman");
    }

    @Test
    @DisplayName("Değerlendirme: son tur değilse sonraki soru, son turdaysa özet zorunlu")
    void evaluation() {
        InterviewEvaluationResult withNext = new InterviewEvaluationResult(60, List.of(), List.of("X"), "İdeal",
                new InterviewQuestionResult("Sonraki?", "Proje"), "");
        InterviewEvaluationResult lastTurn = new InterviewEvaluationResult(60, List.of(), List.of(), "İdeal",
                new InterviewQuestionResult("", ""), "Genel değerlendirme");

        assertThatCode(() -> validator.validateEvaluation(withNext, false)).doesNotThrowAnyException();
        assertThatCode(() -> validator.validateEvaluation(lastTurn, true)).doesNotThrowAnyException();
        assertThatThrownBy(() -> validator.validateEvaluation(lastTurn, false)).isInstanceOf(AiResponseValidationException.class);
        assertThatThrownBy(() -> validator.validateEvaluation(withNext, true)).isInstanceOf(AiResponseValidationException.class);
    }

    @Test
    @DisplayName("Şüpheli skor: >= 85 ama aranan yetkinliklerin %20'sinden azı eşleşiyorsa")
    void suspiciousScore() {
        List<String> required = List.of("Java", "Spring Boot", "PostgreSQL", "Docker", "Kubernetes", "Kafka");

        assertThat(AiResponseValidator.isSuspiciousScore(95, List.of("Python"), required)).isTrue();
        assertThat(AiResponseValidator.isSuspiciousScore(95, List.of(" java ", "spring boot"), required)).isFalse();
        assertThat(AiResponseValidator.isSuspiciousScore(80, List.of(), required)).isFalse();
        assertThat(AiResponseValidator.isSuspiciousScore(95, List.of(), List.of())).isFalse();
    }

    @Test
    @DisplayName("Yetkinlik karşılaştırması Türkçe İ/ı farkına takılmaz, 'API' bozulmaz")
    void turkishCaseFolding() {
        assertThat(AiResponseValidator.foldCase("İngilizce")).isEqualTo("ingilizce");
        assertThat(AiResponseValidator.foldCase("INGILIZCE")).isEqualTo("ingilizce");
        assertThat(AiResponseValidator.foldCase("API")).isEqualTo("api");
        assertThat(AiResponseValidator.isSuspiciousScore(95, List.of("İngilizce"), List.of("ingilizce", "Java"))).isFalse();
    }

    private void assertInvalid(AiAnalysisResult result, String messagePart) {
        assertThatThrownBy(() -> validator.validateAnalysis(result))
                .isInstanceOf(AiResponseValidationException.class)
                .hasMessageContaining(messagePart);
    }

    private static AiAnalysisResult copy(AiAnalysisResult r, int score, List<RoadmapWeekDto> weeks,
                                         List<String> questions, List<String> strengths) {
        return new AiAnalysisResult(r.candidateName(), score, r.scoreRationale(), r.matchedSkills(), strengths,
                r.missingSkills(), r.summary(), weeks, questions);
    }
}
