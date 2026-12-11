package com.example.aihire.exception;

/**
 * Bean Validation ile yakalanamayan genel hatalı istekler (400).
 * Örnek: toplu yüklemede 15'ten fazla dosya gönderilmesi.
 */
public class BadRequestException extends ApiException {

    public BadRequestException(String message) {
        super(ErrorCode.BAD_REQUEST, message);
    }
}
