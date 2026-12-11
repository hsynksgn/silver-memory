package com.example.aihire.controller;

import com.example.aihire.dto.response.BatchUploadResponse;
import com.example.aihire.security.UserPrincipal;
import com.example.aihire.service.BatchUploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Toplu yükleme ilerlemesi (yükleme ucu {@link ApplicationController}'dadır).
 */
@RestController
@RequestMapping("/api/batches")
@Tag(name = "Başvurular")
public class BatchUploadController {

    private final BatchUploadService batchUploadService;

    public BatchUploadController(BatchUploadService batchUploadService) {
        this.batchUploadService = batchUploadService;
    }

    /** Batch durumu ve dosya bazında sonuçlar; yalnızca yüklemeyi yapan İK görür. */
    @GetMapping("/{id}")
    @PreAuthorize("hasRole('RECRUITER')")
    @Operation(summary = "Toplu yükleme durumu")
    public BatchUploadResponse get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return batchUploadService.getBatch(id, principal);
    }
}
