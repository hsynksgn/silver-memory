package com.example.aihire.exception;

/**
 * Kullanıcının beklediği bir AI çağrısında toplam süre sınırı ({@code gemini.sync-deadline}) doldu.
 * <p>
 * Geçici bir hatadır (503): servis yavaş ya da yoğundur, biraz sonra tekrar denenebilir. Ama çağrı içinde
 * yeniden denenmez; amaç, web/mobil istemci ve Nginx bağlantıyı kesmeden önce kullanıcıya anlaşılır bir
 * Türkçe mesaj döndürmektir.
 */
public class AiDeadlineExceededException extends ExternalAiException {

    public AiDeadlineExceededException() {
        super("Yapay zekâ servisi şu anda yavaş yanıt veriyor. Lütfen birkaç dakika sonra yeniden deneyin.", true, null);
    }
}
