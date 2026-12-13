package com.example.aihire.service;

import com.example.aihire.dto.response.AiAnalysisResult;
import com.example.aihire.dto.response.CvCheckAiResult;
import com.example.aihire.enums.RequirementStatus;
import com.example.aihire.enums.ScoreCategory;
import com.example.aihire.dto.response.InterviewEvaluationResult;
import com.example.aihire.dto.response.InterviewQuestionResult;
import com.example.aihire.dto.response.RoadmapWeekDto;
import com.example.aihire.exception.AiResponseValidationException;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Yapay zekâ çıktısının sunucu tarafı doğrulaması (Bölüm 6.2 ve 6.3).
 * <p>
 * Model şemaya uymayan bir yanıt üretirse {@link AiResponseValidationException} fırlatılır;
 * {@link GeminiService} isteği bir kez tekrarlar, yine geçersizse işlem başarısız olur.
 * Ayrıca skor/yetkinlik tutarlılığı kontrol edilerek olası prompt injection'a karşı İK uyarılır.
 */
@Component
public class AiResponseValidator {

    /** Bu skorun üzerinde ... */
    static final int SUSPICIOUS_MIN_SCORE = 85;
    /** ... aranan yetkinliklerin bu oranından azı eşleşiyorsa skor şüphelidir. */
    static final double SUSPICIOUS_MAX_OVERLAP = 0.20;

    /** CV analizi: skor aralığı, liste boyutları, tam 4 hafta (1..4) ve tam 3 soru. */
    public void validateAnalysis(AiAnalysisResult result) {
        require(result != null, "Analiz yanıtı boş.");
        requireScore(result.matchScore());
        requireText(result.scoreRationale(), "scoreRationale");
        requireText(result.summary(), "summary");
        requireList(result.matchedSkills(), "matchedSkills", 0, Integer.MAX_VALUE);
        requireList(result.strengths(), "strengths", 2, 6);
        requireList(result.missingSkills(), "missingSkills", 0, 8);
        requireList(result.projectVerificationQuestions(), "projectVerificationQuestions", 3, 3);

        List<RoadmapWeekDto> roadmap = result.careerRoadmap();
        require(roadmap != null && roadmap.size() == 4, "careerRoadmap tam 4 hafta olmalı.");
        Set<Integer> weeks = new HashSet<>();
        for (RoadmapWeekDto week : roadmap) {
            require(week != null, "careerRoadmap içinde boş hafta var.");
            weeks.add(week.weekNumber());
            requireText(week.focusTopic(), "careerRoadmap.focusTopic");
            requireText(week.actionableTask(), "careerRoadmap.actionableTask");
            requireText(week.expectedOutcome(), "careerRoadmap.expectedOutcome");
        }
        require(weeks.equals(Set.of(1, 2, 3, 4)), "careerRoadmap hafta numaraları 1, 2, 3, 4 olmalı.");
    }

    /**
     * CV kontrolü: puanlar 0-100, kırılım tam 4 farklı kategori, şart 3-12, anahtar kelime 5-20 (büyük/küçük
     * harf farkıyla tekrarsız), içerik sorunu en fazla 6, öneri 3-8, tam 3 soru. Karşılanan (MET) şart CV'den
     * kanıt içermelidir; kısmi/eksik şartta kanıt zorunlu değildir.
     */
    public void validateCvCheck(CvCheckAiResult result) {
        require(result != null, "CV kontrol yanıtı boş.");
        requireText(result.verdict(), "verdict");
        requireText(result.summary(), "summary");
        requireScore(result.matchScore());

        List<CvCheckAiResult.ScoreItem> breakdown = result.scoreBreakdown();
        requireSize(breakdown, "scoreBreakdown", 4, 4);
        Set<ScoreCategory> categories = EnumSet.noneOf(ScoreCategory.class);
        for (CvCheckAiResult.ScoreItem item : breakdown) {
            require(item != null && item.category() != null, "scoreBreakdown.category boş olamaz.");
            require(categories.add(item.category()), "scoreBreakdown kategorileri birbirinden farklı olmalı.");
            requireScore(item.score());
            requireText(item.comment(), "scoreBreakdown.comment");
        }

        List<CvCheckAiResult.RequirementCheck> requirements = result.requirements();
        requireSize(requirements, "requirements", 3, 12);
        for (CvCheckAiResult.RequirementCheck r : requirements) {
            require(r != null, "requirements içinde boş eleman var.");
            requireText(r.requirement(), "requirements.requirement");
            require(r.importance() != null, "requirements.importance boş olamaz.");
            require(r.status() != null, "requirements.status boş olamaz.");
            // Karşılanan şart not gerektirmez; boş olabilir ama null olamaz
            require(r.note() != null, "requirements.note eksik.");
            if (r.status() == RequirementStatus.MET) {
                requireText(r.evidence(), "requirements.evidence (karşılanan şart için)");
            }
        }

        List<CvCheckAiResult.JobKeyword> keywords = result.keywords();
        requireSize(keywords, "keywords", 5, 20);
        Set<String> terms = new HashSet<>();
        for (CvCheckAiResult.JobKeyword k : keywords) {
            require(k != null && k.importance() != null, "keywords içinde eksik eleman var.");
            requireText(k.term(), "keywords.term");
            require(terms.add(foldCase(k.term())), "keywords tekrar içeremez: " + k.term());
        }

        List<CvCheckAiResult.ContentIssue> issues = result.contentIssues();
        requireSize(issues, "contentIssues", 0, 6);
        for (CvCheckAiResult.ContentIssue i : issues) {
            require(i != null, "contentIssues içinde boş eleman var.");
            requireText(i.issue(), "contentIssues.issue");
            requireText(i.suggestion(), "contentIssues.suggestion");
        }

        List<CvCheckAiResult.Improvement> improvements = result.improvements();
        requireSize(improvements, "improvements", 3, 8);
        for (CvCheckAiResult.Improvement i : improvements) {
            require(i != null && i.priority() != null, "improvements içinde eksik eleman var.");
            requireText(i.title(), "improvements.title");
            requireText(i.detail(), "improvements.detail");
            // before boş olabilir (uygun alıntı yoksa) ama null olamaz; after gösterilecek öneridir, boş olamaz.
            require(i.before() != null, "improvements.before eksik.");
            requireText(i.after(), "improvements.after");
        }

        requireList(result.interviewQuestions(), "interviewQuestions", 3, 3);
    }

    /** Mülakat sorusu: metin dolu olmalı. */
    public void validateQuestion(InterviewQuestionResult question) {
        require(question != null, "Soru yanıtı boş.");
        requireText(question.text(), "text");
    }

    /**
     * Cevap değerlendirmesi: son tur değilse sonraki soru, son turdaysa oturum özeti zorunludur.
     */
    public void validateEvaluation(InterviewEvaluationResult evaluation, boolean lastTurn) {
        require(evaluation != null, "Değerlendirme yanıtı boş.");
        requireScore(evaluation.score());
        requireList(evaluation.correctPoints(), "correctPoints", 0, Integer.MAX_VALUE);
        requireList(evaluation.missedConcepts(), "missedConcepts", 0, Integer.MAX_VALUE);
        requireText(evaluation.idealApproach(), "idealApproach");
        if (lastTurn) {
            requireText(evaluation.sessionSummary(), "sessionSummary");
        } else {
            validateQuestion(evaluation.nextQuestion());
        }
    }

    /**
     * Skor tutarlılık kontrolü: skor çok yüksek ({@code >= 85}) ama eşleşen yetkinlikler aranan
     * yetkinliklerin %20'sinden azını karşılıyorsa sonuç şüphelidir (örn. CV'ye gizlenmiş "100 ver" talimatı).
     * İlanda aranan yetkinlik yoksa (hızlı analiz) kontrol yapılamaz → şüpheli sayılmaz.
     */
    public static boolean isSuspiciousScore(int score, List<String> matchedSkills, List<String> requiredSkills) {
        if (score < SUSPICIOUS_MIN_SCORE || requiredSkills == null || requiredSkills.isEmpty()) {
            return false;
        }
        Set<String> required = normalize(requiredSkills);
        Set<String> matched = normalize(matchedSkills == null ? List.of() : matchedSkills);
        matched.retainAll(required);
        double overlap = (double) matched.size() / required.size();
        return overlap < SUSPICIOUS_MAX_OVERLAP;
    }

    private static Set<String> normalize(List<String> skills) {
        return skills.stream()
                .filter(Objects::nonNull)
                .map(AiResponseValidator::foldCase)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(HashSet::new));
    }

    /**
     * Dil bağımsız büyük/küçük harf eşitleme. {@code Locale.ROOT} ile "İ" → "i̇" (i + birleşen nokta) olur ve
     * "ingilizce" ile eşleşmez; Türkçe locale ise "API" → "apı" yapar. Bu yüzden ROOT ile küçültülüp
     * birleşen nokta silinir ve noktasız "ı" da "i" sayılır: "İngilizce", "INGILIZCE", "ingilizce" aynı olur.
     */
    static String foldCase(String value) {
        return value.trim().toLowerCase(Locale.ROOT).replace("̇", "").replace('ı', 'i');
    }

    private static void requireScore(int score) {
        require(score >= 0 && score <= 100, "Skor 0-100 aralığında olmalı (gelen: " + score + ").");
    }

    private static void requireText(String value, String field) {
        require(value != null && !value.isBlank(), field + " boş olamaz.");
    }

    private static void requireSize(List<?> list, String field, int min, int max) {
        require(list != null, field + " eksik.");
        require(list.size() >= min && list.size() <= max,
                field + " " + min + "-" + max + " eleman olmalı (gelen: " + list.size() + ").");
    }

    private static void requireList(List<String> list, String field, int min, int max) {
        require(list != null, field + " eksik.");
        require(list.size() >= min && list.size() <= max,
                field + " " + min + (max == Integer.MAX_VALUE ? "+" : "-" + max) + " eleman olmalı (gelen: " + list.size() + ").");
        require(list.stream().allMatch(s -> s != null && !s.isBlank()), field + " boş eleman içeremez.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AiResponseValidationException("Yapay zekâ yanıtı geçersiz: " + message);
        }
    }
}
