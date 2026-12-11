package com.example.aihire.security;

import com.example.aihire.dto.response.SseTicketResponse;
import com.example.aihire.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static com.example.aihire.support.SecurityTestData.app;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * SseTicketService birim testleri: tek kullanımlık ve kısa ömürlü olma kuralları.
 */
class SseTicketServiceTest {

    private static final Instant START = Instant.parse("2026-12-08T10:00:00Z");

    private MutableClock clock;
    private SseTicketService service;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(START);
        service = new SseTicketService(app(Duration.ofSeconds(60)), clock);
    }

    @Test
    @DisplayName("Ticket bir kez kullanılabilir ve sahibinin id'sini verir")
    void singleUse() {
        SseTicketResponse ticket = service.issue(7L);

        assertThat(ticket.expiresAt()).isEqualTo(START.plusSeconds(60));
        assertThat(service.consume(ticket.ticket())).contains(7L);
        // İkinci kullanım reddedilir
        assertThat(service.consume(ticket.ticket())).isEmpty();
    }

    @Test
    @DisplayName("Süresi dolan ticket reddedilir")
    void expired() {
        SseTicketResponse ticket = service.issue(7L);
        clock.advance(Duration.ofSeconds(60));

        assertThat(service.consume(ticket.ticket())).isEmpty();
    }

    @Test
    @DisplayName("Bilinmeyen, boş veya null ticket reddedilir")
    void unknown() {
        assertThat(service.consume("uydurma-ticket")).isEmpty();
        assertThat(service.consume(" ")).isEmpty();
        assertThat(service.consume(null)).isEmpty();
    }

    @Test
    @DisplayName("Her ticket benzersiz ve URL'de güvenli karakterlerden oluşur")
    void uniqueAndUrlSafe() {
        String first = service.issue(1L).ticket();
        String second = service.issue(1L).ticket();

        assertThat(first).isNotEqualTo(second).matches("[A-Za-z0-9_-]{43}");
    }
}
