package com.example.aihire.exception;

import org.springframework.http.HttpStatus;

/**
 * Uygulamaya özgü tüm iş hatalarının ortak atası.
 * <p>
 * Servis katmanı bu sınıftan türeyen bir exception fırlattığında
 * {@link GlobalExceptionHandler} onu yakalar ve {@link ErrorCode}'a göre
 * doğru HTTP durumuyla standart bir ErrorResponse döner.
 * RuntimeException olduğu için metot imzalarında "throws" yazmak gerekmez
 * ve @Transactional metotlarda otomatik rollback tetikler.
 */
public abstract class ApiException extends RuntimeException {

    private final ErrorCode errorCode;

    protected ApiException(ErrorCode errorCode, String message) {
        super(message != null ? message : errorCode.getDefaultMessage());
        this.errorCode = errorCode;
    }

    protected ApiException(ErrorCode errorCode, String message, Throwable cause) {
        super(message != null ? message : errorCode.getDefaultMessage(), cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public HttpStatus getStatus() {
        return errorCode.getStatus();
    }
}
