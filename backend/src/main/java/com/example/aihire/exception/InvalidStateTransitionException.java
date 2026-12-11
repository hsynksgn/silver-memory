package com.example.aihire.exception;

/**
 * Kaydın mevcut durumu istenen işleme izin vermiyor (409).
 * Örnekler: PROCESSING durumundaki başvuruyu SHORTLISTED yapmak,
 * cevaplanmış bir mülakat turunu tekrar cevaplamak.
 */
public class InvalidStateTransitionException extends ApiException {

    public InvalidStateTransitionException(String message) {
        super(ErrorCode.INVALID_STATE_TRANSITION, message);
    }

    /** Durum geçişi için standart mesaj üretir. */
    public static InvalidStateTransitionException of(Enum<?> from, Enum<?> to) {
        return new InvalidStateTransitionException(from + " durumundaki kayıt " + to + " durumuna geçirilemez.");
    }
}
