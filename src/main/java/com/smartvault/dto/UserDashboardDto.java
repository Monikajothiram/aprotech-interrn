package com.smartvault.dto;

import java.util.List;

public record UserDashboardDto(
        long totalDocuments,
        long totalFolders,
        long quotaBytes,
        long usedBytes,
        long remainingBytes,
        String formattedQuota,
        String formattedUsed,
        String formattedRemaining,
        double usagePercentage,
        long sharedByMeCount,
        long sharedWithMeCount,
        long recentUploadsCount,
        long recentDownloadsCount,
        long favoriteCount,
        long recycleBinCount,
        long unreadNotifications,
        List<CategoryStatDto> categoryStats,
        List<DailyTrendDto> weeklyUploads,
        List<DocumentDto> recentDocuments,
        List<AuditLogDto> recentActivities
) {
}
