package com.smartvault.dto;

import java.time.Instant;

public record AuditLogDto(
        String eventUuid,
        Long userId,
        String userEmail,
        String action,
        String resourceType,
        String resourceId,
        String result,
        String description,
        String ipAddress,
        Instant createdAt
) {
}
