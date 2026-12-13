package com.example.aihire.service;

import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.CvCheckAiResult;
import com.example.aihire.dto.response.CvCheckAiResult.ContentIssue;
import com.example.aihire.dto.response.CvCheckAiResult.Improvement;
import com.example.aihire.dto.response.CvCheckAiResult.JobKeyword;
import com.example.aihire.dto.response.CvCheckAiResult.RequirementCheck;
import com.example.aihire.dto.response.CvCheckAiResult.ScoreItem;
import com.example.aihire.enums.ImprovementPriority;
import com.example.aihire.enums.RequirementImportance;
import com.example.aihire.enums.RequirementStatus;
import com.example.aihire.enums.ScoreCategory;
import com.example.aihire.dto.response.InterviewEvaluationResult;
import com.example.aihire.dto.response.InterviewQuestionResult;
import com.example.aihire.dto.response.RoadmapWeekDto;
import com.example.aihire.exception.AiResponseValidationException;
import com.example.aihire.support.AiTestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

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

    // ---------------- CV kontrolü (cv-check) ----------------

    @Test
    @DisplayName("Geçerli CV kontrol sonucu kabul edilir")
    void gecerliCvKontroluKabulEdilir() {
        assertThatCode(() -> validator.validateCvCheck(validCvCheck())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Puan kırılımı tam 4 ve birbirinden farklı kategori olmalı")
    void cvKontroluPuanKirilimiTamDortVeFarkliKategoriOlmali() {
        CvCheckAiResult ok = validCvCheck();
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown().subList(0, 3), ok.requirements(), ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
        List<ScoreItem> dup = List.of(new ScoreItem(ScoreCategory.EXPERIENCE, 70, "a"),
                new ScoreItem(ScoreCategory.EXPERIENCE, 60, "b"),
                new ScoreItem(ScoreCategory.EDUCATION, 50, "c"),
                new ScoreItem(ScoreCategory.PROJECTS, 40, "d"));
        assertCvInvalid(with(ok, ok.matchScore(), dup, ok.requirements(), ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
    }

    @Test
    @DisplayName("Şart sayısı 3 ile 12 arasında olmalı")
    void cvKontroluSartSayisi3ile12Arasinda() {
        CvCheckAiResult ok = validCvCheck();
        for (int n : new int[]{2, 13}) {
            assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), requirements(n), ok.keywords(),
                    ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
        }
        for (int n : new int[]{3, 12}) {
            CvCheckAiResult r = with(ok, ok.matchScore(), ok.scoreBreakdown(), requirements(n), ok.keywords(),
                    ok.contentIssues(), ok.improvements(), ok.interviewQuestions());
            assertThatCode(() -> validator.validateCvCheck(r)).doesNotThrowAnyException();
        }
    }

    @Test
    @DisplayName("Anahtar kelime 5-20 adet ve büyük/küçük harf farkıyla tekrarsız olmalı")
    void cvKontroluAnahtarKelime5ile20VeTekrarsiz() {
        CvCheckAiResult ok = validCvCheck();
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), keywords(4),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), keywords(21),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
        List<JobKeyword> dup = new ArrayList<>(keywords(5));
        dup.set(0, new JobKeyword("Java", RequirementImportance.REQUIRED));
        dup.set(1, new JobKeyword("java", RequirementImportance.PREFERRED));
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), dup,
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
    }

    @Test
    @DisplayName("Öneri sayısı 3 ile 8 arasında olmalı")
    void cvKontroluOneri3ile8Arasinda() {
        CvCheckAiResult ok = validCvCheck();
        for (int n : new int[]{2, 9}) {
            assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), ok.keywords(),
                    ok.contentIssues(), improvements(n), ok.interviewQuestions()));
        }
    }

    @Test
    @DisplayName("Önerinin after metni boş olamaz; before boş olabilir")
    void cvKontroluOneriAfterBosOlamaz() {
        CvCheckAiResult ok = validCvCheck();
        for (String after : new String[]{"", "  "}) {
            List<Improvement> blank = new ArrayList<>(ok.improvements());
            blank.set(0, new Improvement(ImprovementPriority.HIGH, "Başlık", "Ayrıntı", "Eski metin", after));
            assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), ok.keywords(),
                    ok.contentIssues(), blank, ok.interviewQuestions()));
        }
        List<Improvement> noBefore = new ArrayList<>(ok.improvements());
        noBefore.set(0, new Improvement(ImprovementPriority.HIGH, "Başlık", "Ayrıntı", "", "Yeni metin"));
        CvCheckAiResult r = with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), ok.keywords(),
                ok.contentIssues(), noBefore, ok.interviewQuestions());
        assertThatCode(() -> validator.validateCvCheck(r)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("İçerik sorunu en fazla 6 olabilir")
    void cvKontroluIcerikSorunuEnFazla6() {
        CvCheckAiResult ok = validCvCheck();
        List<ContentIssue> seven = IntStream.range(0, 7).mapToObj(i -> new ContentIssue("Sorun " + i, "Öneri")).toList();
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), ok.keywords(),
                seven, ok.improvements(), ok.interviewQuestions()));
        CvCheckAiResult none = with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), ok.keywords(),
                List.of(), ok.improvements(), ok.interviewQuestions());
        assertThatCode(() -> validator.validateCvCheck(none)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Mülakat sorusu tam 3 olmalı")
    void cvKontroluTamUcSoru() {
        CvCheckAiResult ok = validCvCheck();
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), ok.keywords(),
                ok.contentIssues(), ok.improvements(), List.of("S1?", "S2?")));
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), ok.requirements(), ok.keywords(),
                ok.contentIssues(), ok.improvements(), List.of("S1?", "S2?", "S3?", "S4?")));
    }

    @Test
    @DisplayName("Karşılanan şart CV'den kanıt içermeli; eksik şart kanıtsız kabul edilir")
    void karsilananSartKanitIcermeli() {
        CvCheckAiResult ok = validCvCheck();
        List<RequirementCheck> met = new ArrayList<>(ok.requirements());
        met.set(0, new RequirementCheck("Java", RequirementImportance.REQUIRED, RequirementStatus.MET, " ", "not"));
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), met, ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
        List<RequirementCheck> missing = new ArrayList<>(ok.requirements());
        missing.set(0, new RequirementCheck("Java", RequirementImportance.REQUIRED, RequirementStatus.MISSING, "", "not"));
        CvCheckAiResult r = with(ok, ok.matchScore(), ok.scoreBreakdown(), missing, ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions());
        assertThatCode(() -> validator.validateCvCheck(r)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Puanlar 0-100 olmalı; boş liste reddedilir")
    void cvKontroluPuanlar0ile100() {
        CvCheckAiResult ok = validCvCheck();
        assertCvInvalid(with(ok, 101, ok.scoreBreakdown(), ok.requirements(), ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
        List<ScoreItem> bad = new ArrayList<>(ok.scoreBreakdown());
        bad.set(0, new ScoreItem(ScoreCategory.TECHNICAL_SKILLS, -1, "x"));
        assertCvInvalid(with(ok, ok.matchScore(), bad, ok.requirements(), ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), null, ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
    }

    @Test
    @DisplayName("Şart notu boş olabilir (karşılanan şart not gerektirmez) ama null olamaz")
    void sartNotuBosOlabilir() {
        CvCheckAiResult ok = validCvCheck();
        List<RequirementCheck> blank = new ArrayList<>(ok.requirements());
        blank.set(0, new RequirementCheck("Java", RequirementImportance.REQUIRED, RequirementStatus.MET, "Java 4 yıl", ""));
        CvCheckAiResult r = with(ok, ok.matchScore(), ok.scoreBreakdown(), blank, ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions());
        assertThatCode(() -> validator.validateCvCheck(r)).doesNotThrowAnyException();
        List<RequirementCheck> nul = new ArrayList<>(ok.requirements());
        nul.set(0, new RequirementCheck("Java", RequirementImportance.REQUIRED, RequirementStatus.MET, "Java 4 yıl", null));
        assertCvInvalid(with(ok, ok.matchScore(), ok.scoreBreakdown(), nul, ok.keywords(),
                ok.contentIssues(), ok.improvements(), ok.interviewQuestions()));
    }

    private void assertCvInvalid(CvCheckAiResult result) {
        assertThatThrownBy(() -> validator.validateCvCheck(result)).isInstanceOf(AiResponseValidationException.class);
    }

    private static CvCheckAiResult with(CvCheckAiResult r, int score, List<ScoreItem> breakdown,
                                        List<RequirementCheck> requirements, List<JobKeyword> keywords,
                                        List<ContentIssue> issues, List<Improvement> improvements,
                                        List<String> questions) {
        return new CvCheckAiResult(r.verdict(), r.summary(), score, breakdown, requirements, keywords, issues,
                improvements, questions);
    }

    private static List<RequirementCheck> requirements(int n) {
        return IntStream.range(0, n).mapToObj(i -> new RequirementCheck("Şart " + i, RequirementImportance.REQUIRED,
                RequirementStatus.MET, "CV'den alıntı " + i, "Not")).toList();
    }

    private static List<JobKeyword> keywords(int n) {
        return IntStream.range(0, n).mapToObj(i -> new JobKeyword("Kelime" + i, RequirementImportance.PREFERRED)).toList();
    }

    private static List<Improvement> improvements(int n) {
        return IntStream.range(0, n).mapToObj(i -> new Improvement(ImprovementPriority.HIGH, "Başlık " + i,
                "Ayrıntı", "Eski metin", "Yeni metin [%X]")).toList();
    }

    private static CvCheckAiResult validCvCheck() {
        return new CvCheckAiResult("Güçlü bir aday.", "Özet metni.", 72,
                List.of(new ScoreItem(ScoreCategory.TECHNICAL_SKILLS, 80, "İyi"),
                        new ScoreItem(ScoreCategory.EXPERIENCE, 70, "Orta"),
                        new ScoreItem(ScoreCategory.EDUCATION, 60, "Yeterli"),
                        new ScoreItem(ScoreCategory.PROJECTS, 75, "İyi")),
                requirements(4), keywords(6), List.of(new ContentIssue("Sorun", "Öneri")), improvements(3),
                List.of("S1?", "S2?", "S3?"));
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
