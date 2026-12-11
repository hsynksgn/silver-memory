package com.example.aihire.dto.response;

import java.util.List;

/**
 * Yapay zekânın bir mülakat cevabını değerlendirmesi (structured output şeması).
 *
 * @param score          cevabın puanı (0..100)
 * @param correctPoints  cevaptaki doğru noktalar
 * @param missedConcepts atlanan kavramlar
 * @param idealApproach  ideal cevabın özeti
 * @param nextQuestion   sonraki soru; son turda boş metinli olabilir
 * @param sessionSummary oturum sonu genel değerlendirme; yalnızca son turda dolu
 */
public record InterviewEvaluationResult(
        int score,
        List<String> correctPoints,
        List<String> missedConcepts,
        String idealApproach,
        InterviewQuestionResult nextQuestion,
        String sessionSummary
) {
}
