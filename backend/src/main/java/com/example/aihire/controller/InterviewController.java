package com.example.aihire.controller;

import com.example.aihire.dto.request.ShareInterviewRequest;
import com.example.aihire.dto.request.SubmitAnswerRequest;
import com.example.aihire.dto.response.InterviewSessionResponse;
import com.example.aihire.dto.response.SubmitAnswerResponse;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.InterviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Adaptif mülakat simülasyonu (Bölüm 6.6, Bölüm 8). Görünürlük kuralları Bölüm 7'deki gibidir.
 */
@RestController
@RequestMapping("/api/interviews")
@Tag(name = "Mülakat")
public class InterviewController {

    private final InterviewService interviewService;

    public InterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    /** Oturumu başlatır ve ilk soruyu döner. */
    @PostMapping("/start/{applicationId}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Mülakat başlat")
    public InterviewSessionResponse start(@PathVariable Long applicationId, @AuthenticationPrincipal UserPrincipal principal) {
        return interviewService.start(applicationId, principal);
    }

    /** Mevcut turun cevabı → puan, geri bildirim ve sonraki soru. */
    @PostMapping("/{sessionId}/answer")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Cevap gönder")
    public SubmitAnswerResponse answer(@PathVariable Long sessionId, @AuthenticationPrincipal UserPrincipal principal,
                                       @Valid @RequestBody SubmitAnswerRequest request) {
        return interviewService.submitAnswer(sessionId, principal, request);
    }

    @GetMapping("/{sessionId}")
    @Operation(summary = "Mülakat raporu")
    public InterviewSessionResponse get(@PathVariable Long sessionId, @AuthenticationPrincipal UserPrincipal principal) {
        return interviewService.getSession(sessionId, principal);
    }

    @GetMapping
    @Operation(summary = "Başvurunun mülakat oturumları")
    public List<InterviewSessionResponse> list(@RequestParam Long applicationId, @AuthenticationPrincipal UserPrincipal principal) {
        return interviewService.listForApplication(applicationId, principal);
    }

    /** Raporu ilan sahibi İK ile paylaşır veya paylaşımı geri alır. */
    @PatchMapping("/{sessionId}/share")
    @PreAuthorize("hasRole('CANDIDATE')")
    @Operation(summary = "Raporu paylaş / paylaşımı kaldır")
    public InterviewSessionResponse share(@PathVariable Long sessionId, @AuthenticationPrincipal UserPrincipal principal,
                                          @Valid @RequestBody ShareInterviewRequest request) {
        return interviewService.share(sessionId, principal, request.shared());
    }
}
