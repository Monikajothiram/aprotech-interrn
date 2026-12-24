package com.smartvault.dto;

import java.time.Instant;
import java.util.List;

public record UserDto(
        String userUuid,
        String email,
        String fullName,
        boolean active,
        List<String> roles,
        long quotaBytes,
        long usedBytes,
        String formattedQuota,
        String formattedUsed,
        double usagePercentage,
        String theme,
        String timezone,
        String defaultView,
        int itemsPerPage,
        Instant lastLoginAt,
        Instant createdAt
) {
}
