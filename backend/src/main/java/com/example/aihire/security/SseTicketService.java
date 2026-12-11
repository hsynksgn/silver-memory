package com.example.aihire.security;

import com.example.aihire.config.AppProperties;
import com.example.aihire.dto.response.SseTicketResponse;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * SSE bağlantıları için kısa ömürlü, tek kullanımlık bilet (ticket) üretir ve doğrular.
 * <p>
 * Neden gerekli? Tarayıcının {@code EventSource}'u header gönderemez; JWT'yi URL'ye koymak ise
 * token'ı sunucu/proxy loglarına ve tarayıcı geçmişine sızdırır. Bunun yerine:
 * <ol>
 *   <li>İstemci JWT ile {@code POST /api/sse/ticket} çağırır ve 60 sn geçerli bir ticket alır.</li>
 *   <li>{@code GET /api/sse/subscribe?ticket=...} ile bağlanır; ticket ilk kullanımda silinir.</li>
 * </ol>
 * Ticket 256 bit rastgele değerdir (tahmin edilemez). Loga sızsa bile çoktan kullanılmış veya süresi dolmuş olur.
 * Biletler bellekte tutulur (tek instance tasarımı; çoklu instance'ta Redis gibi paylaşılan bir depo gerekir).
 */
@Service
public class SseTicketService {

    private static final int TICKET_BYTES = 32;
    private static final long MAX_OUTSTANDING_TICKETS = 100_000;

    private final SecureRandom random = new SecureRandom();
    private final Cache<String, Ticket> tickets;
    private final Duration ttl;
    private final Clock clock;

    public SseTicketService(AppProperties properties, Clock clock) {
        this.ttl = properties.sse().ticketTtl();
        this.clock = clock;
        // Kullanılmayan biletler TTL sonunda kendiliğinden silinir (bellek sızıntısı olmaz)
        this.tickets = Caffeine.newBuilder()
                .expireAfterWrite(ttl)
                .maximumSize(MAX_OUTSTANDING_TICKETS)
                .build();
    }

    /** Kullanıcı için yeni bir ticket üretir. */
    public SseTicketResponse issue(Long userId) {
        byte[] bytes = new byte[TICKET_BYTES];
        random.nextBytes(bytes);
        // URL'de güvenle taşınabilen Base64 (+ ve / yerine - ve _)
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant expiresAt = clock.instant().plus(ttl);
        tickets.put(value, new Ticket(userId, expiresAt));
        return new SseTicketResponse(value, expiresAt);
    }

    /**
     * Ticket'ı kullanır. Başarılı olsun olmasın ticket silinir; aynı ticket ikinci kez kullanılamaz.
     *
     * @return geçerliyse ticket sahibinin kullanıcı id'si; bilinmiyor, kullanılmış veya süresi dolmuşsa boş
     */
    public Optional<Long> consume(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        // remove atomiktir: aynı ticket'la gelen iki eşzamanlı istekten yalnızca biri kazanır
        Ticket ticket = tickets.asMap().remove(value);
        if (ticket == null || !clock.instant().isBefore(ticket.expiresAt())) {
            return Optional.empty();
        }
        return Optional.of(ticket.userId());
    }

    private record Ticket(Long userId, Instant expiresAt) {
    }
}
