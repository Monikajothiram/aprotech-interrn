package com.smartvault.dto;

import java.time.Instant;

public record FolderDto(
        String folderUuid,
        String name,
        String parentUuid,
        String parentName,
        boolean deleted,
        Instant deletedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
