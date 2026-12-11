package com.example.aihire.dto.response;

import com.example.aihire.enums.BatchStatus;

/**
 * {@code BATCH_PROGRESS} / {@code BATCH_COMPLETED} SSE olayının içeriği (Bölüm 6.7:
 * {@code {batchId, completed, failed, duplicate, total}}).
 */
public record BatchProgressPayload(
        Long batchId,
        Long jobId,
        int completed,
        int failed,
        int duplicate,
        int total,
        BatchStatus status
) {
}
