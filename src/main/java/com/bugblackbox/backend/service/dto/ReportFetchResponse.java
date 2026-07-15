package com.bugblackbox.backend.service.dto;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;

public record ReportFetchResponse(
    String shareId,
    String rootUrl,
    String version,
    Instant createdAt,
    Instant expiresAt,
    JsonNode report
) {
}
