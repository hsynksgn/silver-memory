package com.example.aihire.exception;

/**
 * Yapay zekâ yanıtı beklenen şemaya uymadı (502).
 * Örnekler: skor 0-100 dışında, yol haritası 4 hafta değil, JSON bozuk.
 */
public class AiResponseValidationException extends ApiException {

    public AiResponseValidationException(String message) {
        super(ErrorCode.AI_INVALID_RESPONSE, message);
    }
}
