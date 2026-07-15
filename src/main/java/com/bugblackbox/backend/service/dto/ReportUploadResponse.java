package com.bugblackbox.backend.service.dto;

import java.time.Instant;

public record ReportUploadResponse(
    String shareId,
    String url,
    Instant expiresAt
) {
}
