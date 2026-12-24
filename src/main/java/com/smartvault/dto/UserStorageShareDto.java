package com.smartvault.dto;

import java.util.List;

public record UserStorageShareDto(
        String userUuid,
        String fullName,
        String email,
        long usedBytes,
        long quotaBytes,
        String formattedUsed,
        String formattedQuota,
        double usagePercentage
) {
}
