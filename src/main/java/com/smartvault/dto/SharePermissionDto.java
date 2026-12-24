package com.smartvault.dto;

import java.time.Instant;

public record SharePermissionDto(
        String permissionUuid,
        String documentUuid,
        String documentTitle,
        String originalFilename,
        String fileExtension,
        String category,
        long currentSizeBytes,
        String formattedSize,
        boolean previewSupported,
        String sharedByName,
        String sharedByEmail,
        String sharedWithUuid,
        String sharedWithName,
        String sharedWithEmail,
        String permissionType,
        Instant expiresAt,
        boolean revoked,
        boolean expired,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
