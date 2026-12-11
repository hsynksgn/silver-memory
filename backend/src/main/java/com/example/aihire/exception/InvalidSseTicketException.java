package com.example.aihire.exception;

/**
 * SSE aboneliğinde bilet yok, geçersiz, süresi dolmuş veya daha önce kullanılmış (401).
 * İstemci yeni bir bilet ({@code POST /api/sse/ticket}) alıp yeniden bağlanmalıdır.
 */
public class InvalidSseTicketException extends ApiException {

    public InvalidSseTicketException() {
        super(ErrorCode.UNAUTHORIZED, "Bildirim bileti geçersiz veya süresi dolmuş. Yeni bilet alıp tekrar bağlanın.");
    }
}
