package com.example.aihire.dto.response;

import com.example.aihire.enums.RequirementImportance;

import java.util.List;

/**
 * Adayın CV kontrolü sonunda gördüğü rapor: Gemini'nin içerik değerlendirmesi ile sunucuda ölçülen ATS bölümü.
 * Hiçbir şey kaydedilmez; ham CV metni, e-posta ve telefon değerleri raporda yer almaz.
 *
 * @param verdict            tek cümlelik genel hüküm
 * @param summary            kısa özet
 * @param matchScore         uyum puanı (0..100)
 * @param scoreBreakdown     kategori puanları
 * @param requirements       ilan şartları
 * @param improvements       iyileştirme önerileri
 * @param interviewQuestions olası mülakat soruları
 * @param ats                ATS ölçümü
 */
public record CvCheckReport(
        String verdict,
        String summary,
        int matchScore,
        List<CvCheckAiResult.ScoreItem> scoreBreakdown,
        List<CvCheckAiResult.RequirementCheck> requirements,
        List<CvCheckAiResult.Improvement> improvements,
        List<String> interviewQuestions,
        Ats ats
) {

    /**
     * ATS ölçümü.
     *
     * @param score           ATS puanı (0..100)
     * @param keywordCoverage anahtar kelime kapsamı (0..100)
     * @param keywords        anahtar kelimeler ve CV'de bulunup bulunmadıkları
     * @param checks          biçim kontrolleri
     * @param contentIssues   içerik sorunları
     */
    public record Ats(int score, int keywordCoverage, List<KeywordMatch> keywords, List<AtsCheck> checks,
                      List<CvCheckAiResult.ContentIssue> contentIssues) {
    }

    /** İlan anahtar kelimesinin CV'de birebir bulunup bulunmadığı. */
    public record KeywordMatch(String term, RequirementImportance importance, boolean found) {
    }

    /** Tek bir ATS biçim kontrolünün sonucu; detail kişisel veri içermez. */
    public record AtsCheck(String key, String label, boolean passed, String detail) {
    }
}
