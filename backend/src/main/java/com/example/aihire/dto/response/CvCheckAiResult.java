package com.example.aihire.dto.response;

import com.example.aihire.enums.ImprovementPriority;
import com.example.aihire.enums.RequirementImportance;
import com.example.aihire.enums.RequirementStatus;
import com.example.aihire.enums.ScoreCategory;

import java.util.List;

/**
 * CV kontrolünde Gemini'den istenen yapılandırılmış içerik değerlendirmesi.
 * <p>
 * ATS'nin ölçülebilen kısmı (biçim, birebir anahtar kelime araması, ATS puanı) bu nesnede değildir;
 * sunucuda ayrıca hesaplanır.
 *
 * @param verdict           tek cümlelik genel hüküm
 * @param summary           kısa özet
 * @param matchScore        uyum puanı (0..100)
 * @param scoreBreakdown    tam 4 kategori, her biri bir kez
 * @param requirements      ilan şartları (3-12)
 * @param keywords          ilandan çıkarılan anahtar kelimeler (5-20, tekrarsız)
 * @param contentIssues     içerik sorunları (0-6)
 * @param improvements      iyileştirme önerileri (3-8)
 * @param interviewQuestions tam 3 olası mülakat sorusu
 */
public record CvCheckAiResult(
        String verdict,
        String summary,
        int matchScore,
        List<ScoreItem> scoreBreakdown,
        List<RequirementCheck> requirements,
        List<JobKeyword> keywords,
        List<ContentIssue> contentIssues,
        List<Improvement> improvements,
        List<String> interviewQuestions
) {

    /** Bir kategorinin puanı ve kısa yorumu. */
    public record ScoreItem(ScoreCategory category, int score, String comment) {
    }

    /** İlan şartı; karşılandıysa CV'den kanıt alıntısı taşır. */
    public record RequirementCheck(String requirement, RequirementImportance importance,
                                   RequirementStatus status, String evidence, String note) {
    }

    /** İlandan çıkarılan anahtar kelime. */
    public record JobKeyword(String term, RequirementImportance importance) {
    }

    /** CV içeriğindeki bir sorun ve çözüm önerisi. */
    public record ContentIssue(String issue, String suggestion) {
    }

    /** Öncelikli iyileştirme önerisi; before CV'den alıntı, after önerilen metindir. */
    public record Improvement(ImprovementPriority priority, String title, String detail,
                              String before, String after) {
    }
}
