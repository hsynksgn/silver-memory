package com.example.aihire.exception;

/**
 * PDF dosyası okunamadı veya içinden yeterli metin çıkarılamadı (422).
 * Örnekler: taranmış görüntü PDF'i, şifreli dosya, 10 sayfadan uzun dosya.
 */
public class PdfProcessingException extends ApiException {

    public PdfProcessingException(String message) {
        super(ErrorCode.PDF_PROCESSING_FAILED, message);
    }

    public PdfProcessingException(String message, Throwable cause) {
        super(ErrorCode.PDF_PROCESSING_FAILED, message, cause);
    }
}
