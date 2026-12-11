package com.example.aihire.exception;

/**
 * Oluşturulmak istenen kayıt zaten var (409).
 * Örnekler: e-posta zaten kayıtlı, aday bu ilana zaten başvurmuş.
 */
public class DuplicateResourceException extends ApiException {

    public DuplicateResourceException(String message) {
        super(ErrorCode.DUPLICATE_RESOURCE, message);
    }
}
