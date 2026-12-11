package com.example.aihire.controller;

import com.example.aihire.dto.response.SseTicketResponse;
import com.example.aihire.exception.InvalidSseTicketException;
import com.example.aihire.security.SseTicketService;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.SseNotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Canlı bildirimler (Bölüm 6.7).
 * <p>
 * Tarayıcının {@code EventSource} API'si Authorization header'ı gönderemez; JWT'yi URL'ye koymak ise token'ı
 * sunucu ve proxy loglarına düşürür. Bu yüzden istemci önce JWT ile kısa ömürlü, tek kullanımlık bir bilet alır
 * ve aboneliği bu biletle açar.
 */
@RestController
@RequestMapping("/api/sse")
@Tag(name = "Bildirimler")
public class SseController {

    private final SseTicketService ticketService;
    private final SseNotificationService notificationService;

    public SseController(SseTicketService ticketService, SseNotificationService notificationService) {
        this.ticketService = ticketService;
        this.notificationService = notificationService;
    }

    @PostMapping("/ticket")
    @Operation(summary = "Tek kullanımlık SSE bileti al")
    public SseTicketResponse ticket(@AuthenticationPrincipal UserPrincipal principal) {
        return ticketService.issue(principal.id());
    }

    /**
     * Bildirim akışı. {@code produces} bilerek verilmez: geçersiz bilette JSON hata yanıtı (401) dönebilmelidir;
     * başarılı yanıtın içerik türünü {@link SseEmitter} zaten {@code text/event-stream} yapar.
     */
    @GetMapping("/subscribe")
    @Operation(summary = "Bildirim akışına abone ol")
    public SseEmitter subscribe(@RequestParam(required = false) String ticket) {
        Long userId = ticketService.consume(ticket).orElseThrow(InvalidSseTicketException::new);
        return notificationService.subscribe(userId);
    }
}
