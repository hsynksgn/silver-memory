package com.example.aihire.service;

import com.example.aihire.config.GeminiProperties;
import com.example.aihire.exception.AiDeadlineExceededException;

import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * Tek bir mantıksal AI işleminin (tüm yeniden denemeler ve doğrulama tekrarı dahil) toplam süre sınırı.
 * <p>
 * Neden: bir Gemini denemesi en kötü durumda bağlantı + okuma zaman aşımı kadar (5 + 60 sn) sürer; üç yeniden
 * deneme ve geçersiz yanıtta bir tekrar eklenince toplam bekleme dakikaları bulur. Oysa web ve mobil istemci
 * 150 sn, Nginx 180 sn sonra bağlantıyı keser; kullanıcı anlaşılır hata yerine genel bir zaman aşımı görür ve
 * sunucu boşuna kota harcamaya devam eder.
 * <p>
 * Kural: ilk deneme her zaman yapılır; sonraki her deneme yalnızca en kötü durumda bile sınırdan önce
 * bitebilecekse başlar. Böylece kullanıcı isteği en fazla {@code gemini.sync-deadline} kadar sürer.
 * Arka plan işleri (başvuru analizi, ilan vektörü) {@link #none()} kullanır; onları bekleyen bir istemci yoktur.
 * <p>
 * Durum taşır (ilk deneme yapıldı mı) ve tek bir thread tarafından kullanılır; her işlem için yenisi oluşturulur.
 */
public final class AiDeadline {

    private static final AiDeadline NONE = new AiDeadline(0, 0, () -> 0L, true);

    private final long deadlineNanos;
    private final long attemptNanos;
    private final LongSupplier clock;
    private final boolean unlimited;
    private boolean firstAttemptStarted;

    private AiDeadline(long deadlineNanos, long attemptNanos, LongSupplier clock, boolean unlimited) {
        this.deadlineNanos = deadlineNanos;
        this.attemptNanos = attemptNanos;
        this.clock = clock;
        this.unlimited = unlimited;
    }

    /** Süre sınırı olmayan (arka plan) işlem. */
    public static AiDeadline none() {
        return NONE;
    }

    /** Kullanıcının yanıtı beklediği işlem: sınır ve deneme süresi Gemini ayarlarından gelir. */
    public static AiDeadline forUserRequest(GeminiProperties properties) {
        return after(properties.syncDeadline(), properties.connectTimeout().plus(properties.readTimeout()), System::nanoTime);
    }

    /**
     * @param budget       işlemin toplam süresi
     * @param attemptWorst bir denemenin en kötü süresi (bağlantı + okuma zaman aşımı)
     * @param clock        nanosaniye saati (testte sahte)
     */
    static AiDeadline after(Duration budget, Duration attemptWorst, LongSupplier clock) {
        return new AiDeadline(clock.getAsLong() + budget.toNanos(), attemptWorst.toNanos(), clock, false);
    }

    /** Sınırsız (arka plan) işlem mi. */
    public boolean isUnlimited() {
        return unlimited;
    }

    /**
     * Yeni bir denemeye yetecek süre var mı; durumu değiştirmez. İlk deneme henüz yapılmadıysa her zaman
     * {@code true}.
     */
    public boolean hasTimeForAttempt() {
        if (unlimited || !firstAttemptStarted) {
            return true;
        }
        return deadlineNanos - clock.getAsLong() >= attemptNanos;
    }

    /**
     * Her denemenin başında çağrılır; süre yetmiyorsa {@link AiDeadlineExceededException} fırlatır.
     * Bu istisna yeniden denenmez ({@code TransientAiFailurePredicate}).
     */
    public void ensureTimeForAttempt() {
        if (unlimited) {
            return;
        }
        if (!hasTimeForAttempt()) {
            throw new AiDeadlineExceededException();
        }
        firstAttemptStarted = true;
    }
}
