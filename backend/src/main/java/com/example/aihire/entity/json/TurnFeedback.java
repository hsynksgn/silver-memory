package com.example.aihire.entity.json;

import java.util.List;

/**
 * Yapay zekânın bir mülakat cevabına verdiği yapılandırılmış geri bildirim.
 * <p>
 * interview_turns.ai_feedback kolonunda JSON nesnesi olarak saklanır.
 *
 * @param correctPoints  cevaptaki doğru noktalar
 * @param missedConcepts adayın atladığı kavramlar
 * @param idealApproach  ideal cevabın kısa özeti
 */
public record TurnFeedback(
        List<String> correctPoints,
        List<String> missedConcepts,
        String idealApproach
) {
}
