package com.example.aihire.dto.response;

import java.util.List;

/**
 * Bir mülakat cevabına verilen yapılandırılmış geri bildirim.
 */
public record TurnFeedbackDto(
        List<String> correctPoints,
        List<String> missedConcepts,
        String idealApproach
) {
}
