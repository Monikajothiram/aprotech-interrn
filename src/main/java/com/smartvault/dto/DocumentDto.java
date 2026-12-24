package com.smartvault.dto;

import java.time.Instant;

public record DocumentDto(
        String documentUuid,
        String title,
        String originalFilename,
        String fileExtension,
        String mimeType,
        String category,
        String categoryLabel,
        long currentSizeBytes,
        long totalVersionsSizeBytes,
        String formattedSize,
        String formattedTotalSize,
        int currentVersionNumber,
        String ownerUuid,
        String ownerName,
        String ownerEmail,
        String folderUuid,
        String folderName,
        boolean favorite,
        boolean deleted,
        boolean previewSupported,
        String accessLevel,
        Instant deletedAt,
        Instant lastAccessedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
