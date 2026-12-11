package com.example.aihire.service;

import com.example.aihire.config.AppProperties;
import com.example.aihire.enums.SseEventType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Gerçek zamanlı bildirimler (Bölüm 6.7).
 * <ul>
 *   <li>Bağlantılar {@code kullanıcı id → emitter listesi} olarak tutulur; aynı kullanıcının birden fazla
 *       sekmesi/cihazı aynı olayı alır.</li>
 *   <li>Kullanıcı başına en fazla {@value #MAX_EMITTERS_PER_USER} bağlantı: sınırsız bağlantı açılarak sunucu
 *       iş parçacıkları/belleği tüketilemesin. Fazlası gelirse en eski bağlantı kapatılır.</li>
 *   <li>Zaman aşımı, tamamlanma ve hata durumunda emitter listeden çıkarılır; yazılamayan (kopmuş)
 *       bağlantılar gönderim sırasında temizlenir.</li>
 *   <li>25 saniyede bir yorum satırı (heartbeat) gönderilir; aradaki proxy'ler boşta bağlantıyı kesmesin.</li>
 * </ul>
 * Bu servis yalnızca bildirim kanalıdır: olay kaçarsa istemci REST ucundan güncel durumu okur.
 * Bellek içi harita tek sunucu (instance) içindir.
 */
@Service
public class SseNotificationService {

    private static final Logger log = LoggerFactory.getLogger(SseNotificationService.class);

    static final int MAX_EMITTERS_PER_USER = 5;

    private final Map<Long, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final long timeoutMillis;

    public SseNotificationService(AppProperties properties) {
        this.timeoutMillis = properties.sse().emitterTimeout().toMillis();
    }

    /**
     * Kullanıcı için yeni bir SSE bağlantısı açar. Kimlik doğrulama (tek kullanımlık ticket) controller'da
     * yapılmış olmalıdır.
     */
    public SseEmitter subscribe(Long userId) {
        SseEmitter emitter = new SseEmitter(timeoutMillis);
        // compute içinde eklenir: aynı anda son bağlantı kapanıp liste haritadan silinirse yeni emitter
        // haritada olmayan "yetim" bir listeye eklenmesin
        CopyOnWriteArrayList<SseEmitter> list = emitters.compute(userId, (id, existing) -> {
            CopyOnWriteArrayList<SseEmitter> target = existing != null ? existing : new CopyOnWriteArrayList<>();
            target.add(emitter);
            return target;
        });
        emitter.onCompletion(() -> remove(userId, emitter));
        // Zaman aşımında bağlantı açıkça kapatılır; aksi halde Spring zaman aşımını hata olarak loglar.
        // complete() ayrıca onCompletion'ı tetikler, kayıt orada da silinir (remove tekrar çağrılabilir).
        emitter.onTimeout(() -> {
            remove(userId, emitter);
            emitter.complete();
        });
        emitter.onError(e -> remove(userId, emitter));

        // Sınır aşıldıysa en eski bağlantıyı kapat
        while (list.size() > MAX_EMITTERS_PER_USER) {
            SseEmitter oldest = list.getFirst();
            remove(userId, oldest);
            oldest.complete();
        }
        // İlk yorum: bazı proxy'ler ilk bayt gelene kadar yanıtı tamponlar; istemci bağlantının açıldığını hemen görür
        trySend(userId, emitter, SseEmitter.event().comment("connected"));
        return emitter;
    }

    /**
     * Kullanıcının açık tüm bağlantılarına olay gönderir. Bağlantısı yoksa olay atılır (istemci sonra REST'ten okur).
     * Çağıranlar bunu commit sonrasında yapmalıdır ({@link AfterCommit}); aksi halde geri alınan bir işlemin
     * bildirimi gidebilir.
     */
    public void send(Long userId, SseEventType type, Object payload) {
        if (userId == null) {
            return;
        }
        List<SseEmitter> list = emitters.get(userId);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            trySend(userId, emitter, SseEmitter.event().name(type.name()).data(payload, MediaType.APPLICATION_JSON));
        }
    }

    /** Proxy'lerin boşta bağlantıyı kesmemesi için tüm bağlantılara yorum satırı gönderir. */
    @Scheduled(fixedRateString = "PT25S", initialDelayString = "PT25S")
    public void heartbeat() {
        emitters.forEach((userId, list) -> {
            for (SseEmitter emitter : list) {
                trySend(userId, emitter, SseEmitter.event().comment("heartbeat"));
            }
        });
    }

    /** Kullanıcının açık bağlantı sayısı (izleme ve test için). */
    public int connectionCount(Long userId) {
        List<SseEmitter> list = emitters.get(userId);
        return list == null ? 0 : list.size();
    }

    private void trySend(Long userId, SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException e) {
            // İstemci bağlantıyı kapatmış: listeden çıkar. Bu normal bir durumdur, hata olarak loglanmaz.
            log.debug("SSE bağlantısı kapalı, kaldırılıyor (kullanıcı {})", userId);
            remove(userId, emitter);
        }
    }

    /** Kullanıcının tüm bağlantılarını kapatır (örn. hesap silindiğinde). */
    public void disconnect(Long userId) {
        List<SseEmitter> list = emitters.remove(userId);
        if (list != null) {
            list.forEach(SseEmitter::complete);
        }
    }

    private void remove(Long userId, SseEmitter emitter) {
        emitters.computeIfPresent(userId, (id, list) -> {
            list.remove(emitter);
            // Boş liste haritada kalmasın (bellek sızıntısı olmasın)
            return list.isEmpty() ? null : list;
        });
    }
}
