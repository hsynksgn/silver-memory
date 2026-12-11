package com.example.aihire.dto.response;

import java.time.Instant;
import java.util.List;

/**
 * KVKK erişim hakkı: kullanıcının sistemdeki tüm verileri (GET /api/users/me/data-export).
 */
public record UserDataExportResponse(
        UserResponse user,
        List<ApplicationDetailResponse> applications,
        List<InterviewSessionResponse> interviewSessions,
        Instant exportedAt
) {
}
