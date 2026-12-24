package com.smartvault.dto;

public record DailyTrendDto(
        String date,
        String label,
        long count
) {
}
