package com.example.aihire.service;

import com.example.aihire.enums.SseEventType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;

import static com.example.aihire.support.SecurityTestData.app;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SSE bağlantı yönetimi: çoklu sekme, kullanıcı başı sınır, kopmuş bağlantıların temizlenmesi.
 */
class SseNotificationServiceTest {

    private final SseNotificationService service = new SseNotificationService(app(Duration.ofSeconds(60)));

    @Test
    @DisplayName("Aynı kullanıcı birden fazla bağlantı açabilir; sınır aşılınca en eski kapatılır")
    void multipleConnectionsWithLimit() {
        for (int i = 0; i < SseNotificationService.MAX_EMITTERS_PER_USER + 2; i++) {
            service.subscribe(1L);
        }
        service.subscribe(2L);

        assertThat(service.connectionCount(1L)).isEqualTo(SseNotificationService.MAX_EMITTERS_PER_USER);
        assertThat(service.connectionCount(2L)).isEqualTo(1);
    }

    @Test
    @DisplayName("Kapanmış bağlantı gönderimde temizlenir; bağlantısı olmayan kullanıcıya gönderim hata vermez")
    void closedEmittersAreRemoved() {
        SseEmitter emitter = service.subscribe(1L);
        emitter.complete();

        service.send(1L, SseEventType.APPLICATION_ANALYZED, "veri");
        service.heartbeat();

        assertThat(service.connectionCount(1L)).isZero();
        assertThatCode(() -> service.send(99L, SseEventType.BATCH_PROGRESS, "veri")).doesNotThrowAnyException();
        assertThatCode(() -> service.send(null, SseEventType.BATCH_PROGRESS, "veri")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Zaman aşımında bağlantı kaydı silinir ve emitter kapatılır (Spring zaman aşımını hata saymaz)")
    void timeoutCompletesEmitter() {
        SseEmitter emitter = service.subscribe(1L);

        // Zaman aşımını Spring'in yaptığı gibi tetikle: kayıtlı zaman aşımı geri çağrısı çalıştırılır.
        // (Gerçek zaman aşımı yalnızca servlet konteynerinde oluşur; MockMvc tetikleyemez.)
        Runnable timeoutCallback = (Runnable) ReflectionTestUtils.getField(emitter, "timeoutCallback");
        timeoutCallback.run();

        assertThat(service.connectionCount(1L)).isZero();
        // complete() çağrıldıysa emitter'a artık yazılamaz
        assertThatThrownBy(() -> emitter.send("geç kalan olay")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("disconnect kullanıcının tüm bağlantılarını kapatır")
    void disconnectClosesAll() {
        service.subscribe(1L);
        service.subscribe(1L);

        service.disconnect(1L);

        assertThat(service.connectionCount(1L)).isZero();
        assertThatCode(() -> service.disconnect(1L)).doesNotThrowAnyException();
    }
}
