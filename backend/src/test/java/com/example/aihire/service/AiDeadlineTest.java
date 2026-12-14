package com.example.aihire.service;

import com.example.aihire.exception.AiDeadlineExceededException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static com.example.aihire.support.SecurityTestData.gemini;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Kullanıcının beklediği AI çağrılarındaki toplam süre sınırı: ilk deneme her zaman yapılır; sonraki her deneme
 * yalnızca en kötü durumda (bağlantı + okuma zaman aşımı) sınırdan önce bitebilecekse başlar.
 * Saat sahte; testler beklemez.
 */
class AiDeadlineTest {

    private final AtomicLong now = new AtomicLong(1_000);

    @Test
    @DisplayName("Kalan süre bir denemenin en kötü süresine yetiyorsa deneme başlar")
    void allowsAttemptWhenTimeRemains() {
        AiDeadline deadline = AiDeadline.after(Duration.ofSeconds(120), Duration.ofSeconds(65), now::get);
        deadline.ensureTimeForAttempt();

        now.addAndGet(Duration.ofSeconds(55).toNanos());

        assertThatCode(deadline::ensureTimeForAttempt).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Kalan süre yetmiyorsa deneme başlamaz, kullanıcıya Türkçe geçici hata döner")
    void refusesAttemptWhenTimeIsShort() {
        AiDeadline deadline = AiDeadline.after(Duration.ofSeconds(120), Duration.ofSeconds(65), now::get);
        deadline.ensureTimeForAttempt();

        now.addAndGet(Duration.ofSeconds(56).toNanos());

        assertThatThrownBy(deadline::ensureTimeForAttempt)
                .isInstanceOf(AiDeadlineExceededException.class)
                .hasMessageContaining("yavaş yanıt veriyor")
                .satisfies(e -> assertThat(((AiDeadlineExceededException) e).isTemporary()).isTrue());
    }

    @Test
    @DisplayName("İlk deneme süre ne olursa olsun yapılır (sınır yalnızca tekrarları keser)")
    void firstAttemptIsAlwaysAllowed() {
        AiDeadline deadline = AiDeadline.after(Duration.ofSeconds(65), Duration.ofSeconds(65), now::get);

        now.addAndGet(Duration.ofSeconds(90).toNanos());

        assertThatCode(deadline::ensureTimeForAttempt).doesNotThrowAnyException();
        assertThatThrownBy(deadline::ensureTimeForAttempt).isInstanceOf(AiDeadlineExceededException.class);
    }

    @Test
    @DisplayName("Sınırsız (arka plan) çağrıda süre hiç dolmaz")
    void noneNeverExpires() {
        assertThatCode(() -> AiDeadline.none().ensureTimeForAttempt()).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Kullanıcı isteği sınırı ayarlardan gelir: toplam süre ve deneme başına bağlantı + okuma")
    void forUserRequestUsesProperties() {
        AiDeadline deadline = AiDeadline.forUserRequest(gemini("k", "m"));

        // Varsayılan test ayarı: 120 sn sınır, 5 + 60 sn deneme → hemen başta deneme başlayabilir
        assertThatCode(deadline::ensureTimeForAttempt).doesNotThrowAnyException();
        assertThat(deadline.isUnlimited()).isFalse();
        assertThat(AiDeadline.none().isUnlimited()).isTrue();
    }
}
