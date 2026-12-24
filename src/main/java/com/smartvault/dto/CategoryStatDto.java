package com.smartvault.dto;

import java.util.List;

public record CategoryStatDto(
        String category,
        String label,
        long count,
        long bytes,
        String formattedBytes
) {
}
