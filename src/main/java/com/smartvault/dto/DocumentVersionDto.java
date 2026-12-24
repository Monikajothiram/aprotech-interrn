package com.smartvault.dto;

import java.time.Instant;

public record DocumentVersionDto(
        String versionUuid,
        int versionNumber,
        String originalFilename,
        String mimeType,
        long fileSizeBytes,
        long encryptedSizeBytes,
        String formattedSize,
        String sha256Checksum,
        String encryptionAlgorithm,
        String masterKeyVersion,
        String changeDescription,
        Integer restoredFromVersion,
        String uploadedByName,
        String uploadedByEmail,
        Instant createdAt
) {
}
