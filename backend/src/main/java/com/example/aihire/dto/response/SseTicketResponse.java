package com.example.aihire.dto.response;

import java.time.Instant;

/**
 * SSE bağlantısı için tek kullanımlık, kısa ömürlü bilet.
 * İstemci bunu GET /api/sse/subscribe?ticket=... ile kullanır; JWT URL'de taşınmaz.
 */
public record SseTicketResponse(
        String ticket,
        Instant expiresAt
) {
}
