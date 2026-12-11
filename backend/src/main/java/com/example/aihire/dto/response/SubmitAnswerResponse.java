package com.example.aihire.dto.response;

import com.example.aihire.enums.DifficultyLevel;
import com.example.aihire.enums.InterviewStatus;

/**
 * Cevap gönderildikten sonra dönen sonuç.
 *
 * @param evaluatedTurn puanlanmış ve geri bildirimi eklenmiş tur
 * @param nextTurn      sıradaki soru; 5. turdan sonra null
 * @param sessionStatus oturumun yeni durumu (5. turdan sonra COMPLETED)
 * @param nextDifficulty sıradaki sorunun zorluğu
 * @param overallScore  oturum tamamlandıysa genel skor, aksi halde null
 */
public record SubmitAnswerResponse(
        InterviewTurnResponse evaluatedTurn,
        InterviewTurnResponse nextTurn,
        InterviewStatus sessionStatus,
        DifficultyLevel nextDifficulty,
        Integer overallScore
) {
}
