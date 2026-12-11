package com.example.aihire.dto.response;

import java.util.List;

/**
 * Yapay zekânın CV + ilan analizinin yapılandırılmış sonucu.
 * <p>
 * Gemini'den structured output olarak bu şemada JSON istenir; aynı nesne
 * hızlı analiz (quick-analyze) ucunun yanıtı olarak da döner.
 *
 * @param candidateName                CV'den çıkarılan aday adı (yalnızca görüntüleme amaçlı, puanlamada kullanılmaz)
 * @param matchScore                   uyum skoru (0..100)
 * @param scoreRationale               skorun 2-4 cümlelik gerekçesi
 * @param matchedSkills                ilanla eşleşen yetkinlikler
 * @param strengths                    güçlü yönler (2-6 adet)
 * @param missingSkills                eksik yetkinlikler (0-8 adet)
 * @param summary                      İK ve aday için özet
 * @param careerRoadmap                tam 4 haftalık plan
 * @param projectVerificationQuestions CV'deki projelere dayalı tam 3 soru
 */
public record AiAnalysisResult(
        String candidateName,
        int matchScore,
        String scoreRationale,
        List<String> matchedSkills,
        List<String> strengths,
        List<String> missingSkills,
        String summary,
        List<RoadmapWeekDto> careerRoadmap,
        List<String> projectVerificationQuestions
) {
}
