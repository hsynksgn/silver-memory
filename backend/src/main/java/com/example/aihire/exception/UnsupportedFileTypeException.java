package com.example.aihire.exception;

/**
 * Yüklenen dosya PDF değil (415).
 * Dosya türü uzantıya göre değil, dosyanın ilk baytlarına (%PDF-) bakılarak belirlenir.
 */
public class UnsupportedFileTypeException extends ApiException {

    public UnsupportedFileTypeException(String message) {
        super(ErrorCode.UNSUPPORTED_MEDIA_TYPE, message);
    }
}
