package com.example.aihire.dto.response;

/**
 * İK'nın kendi ilan listesindeki satır: ilan + başvuru sayısı ({@code GET /api/jobs/mine}, Bölüm 8:
 * "aktif + kapalı, başvuru sayılarıyla").
 */
public record RecruiterJobResponse(JobPostingResponse job, long applicationCount) {
}
