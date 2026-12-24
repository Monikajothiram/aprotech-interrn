package com.smartvault.dto;

import java.util.List;

public record AdminDashboardDto(
        long totalUsers,
        long activeUsers,
        long disabledUsers,
        long totalDocuments,
        long deletedDocuments,
        long totalUsedBytes,
        long totalQuotaBytes,
        String formattedTotalUsed,
        String formattedTotalQuota,
        long failedLoginsLast24h,
        long failedLoginsLast7d,
        long unauthorizedAccessLast7d,
        List<DailyTrendDto> dailyUploads,
        List<DailyTrendDto> dailyFailedLogins,
        List<CategoryStatDto> categoryDistribution,
        List<UserStorageShareDto> userStorageDistribution,
        List<AuditLogDto> recentSecurityEvents
) {
}
