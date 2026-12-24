package com.smartvault.dto;

import java.time.Instant;

public record NotificationDto(
        String notificationUuid,
        String type,
        String title,
        String message,
        String resourceType,
        String resourceUuid,
        boolean read,
        Instant readAt,
        Instant createdAt
) {
}
