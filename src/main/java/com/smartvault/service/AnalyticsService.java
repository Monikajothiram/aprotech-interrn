package com.smartvault.service;

import com.smartvault.dto.*;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.DocumentCategory;
import com.smartvault.entity.StorageQuota;
import com.smartvault.entity.User;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.repository.*;
import com.smartvault.util.FormatUtil;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AnalyticsService {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter SHORT_LABEL_FMT = DateTimeFormatter.ofPattern("MMM dd");

    private final DocumentRepository documentRepository;
    private final FolderRepository folderRepository;
    private final DocumentPermissionRepository permissionRepository;
    private final StorageQuotaService quotaService;
    private final StorageQuotaRepository quotaRepository;
    private final AuditLogRepository auditLogRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public AnalyticsService(DocumentRepository documentRepository,
                            FolderRepository folderRepository,
                            DocumentPermissionRepository permissionRepository,
                            StorageQuotaService quotaService,
                            StorageQuotaRepository quotaRepository,
                            AuditLogRepository auditLogRepository,
                            NotificationRepository notificationRepository,
                            UserRepository userRepository) {
        this.documentRepository = documentRepository;
        this.folderRepository = folderRepository;
        this.permissionRepository = permissionRepository;
        this.quotaService = quotaService;
        this.quotaRepository = quotaRepository;
        this.auditLogRepository = auditLogRepository;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserDashboardDto buildUserDashboard(User user) {
        Long userId = user.getId();
        Instant now = Instant.now();
        Instant sevenDaysAgo = now.minus(7, ChronoUnit.DAYS);

        long totalDocs = documentRepository.countByOwnerIdAndDeletedFalse(userId);
        long totalFolders = folderRepository.countByOwnerIdAndDeletedFalse(userId);
        StorageQuota quota = quotaService.getOrCreateQuota(user);

        long sharedByMe = permissionRepository.countDistinctActiveSharedByUser(userId, now);
        long sharedWithMe = permissionRepository.countActiveSharedWithUser(userId, now);
        long favoriteCount = documentRepository.countByOwnerIdAndFavoriteTrueAndDeletedFalse(userId);
        long recycleCount = documentRepository.countByOwnerIdAndDeletedTrue(userId);
        long unreadNotifs = notificationRepository.countByUserIdAndReadFalse(userId);

        long recentDownloads = auditLogRepository.countByUserIdAndAction(userId, AuditAction.FILE_DOWNLOADED);
        List<Instant> uploadTimes = documentRepository.findUploadTimestampsForOwner(userId, sevenDaysAgo);
        List<DailyTrendDto> weeklyUploads = buildDailySeries(uploadTimes, 7);

        List<CategoryStatDto> categoryStats = mapCategoryStats(documentRepository.aggregateByCategoryForOwner(userId));
        List<DocumentDto> recentDocs = documentRepository.findTop10ByOwnerIdAndDeletedFalseOrderByCreatedAtDesc(userId)
                .stream().map(d -> DtoMapper.toDocumentDto(d, "OWNER")).toList();
        List<AuditLogDto> recentActivities = auditLogRepository.findTop15ByUserIdOrderByCreatedAtDesc(userId)
                .stream().map(DtoMapper::toAuditLogDto).toList();

        return new UserDashboardDto(
                totalDocs,
                totalFolders,
                quota.getQuotaBytes(),
                quota.getUsedBytes(),
                quota.getRemainingBytes(),
                FormatUtil.formatBytes(quota.getQuotaBytes()),
                FormatUtil.formatBytes(quota.getUsedBytes()),
                FormatUtil.formatBytes(quota.getRemainingBytes()),
                Math.round(quota.getUsagePercentage() * 100.0) / 100.0,
                sharedByMe,
                sharedWithMe,
                uploadTimes.size(),
                recentDownloads,
                favoriteCount,
                recycleCount,
                unreadNotifs,
                categoryStats,
                weeklyUploads,
                recentDocs,
                recentActivities
        );
    }

    @Transactional(readOnly = true)
    public AdminDashboardDto buildAdminDashboard() {
        Instant now = Instant.now();
        Instant oneDayAgo = now.minus(1, ChronoUnit.DAYS);
        Instant sevenDaysAgo = now.minus(7, ChronoUnit.DAYS);

        long totalUsers = userRepository.count();
        long activeUsers = userRepository.countByActiveTrue();
        long disabledUsers = userRepository.countByActiveFalse();
        long totalDocs = documentRepository.countByDeletedFalse();
        long deletedDocs = documentRepository.countByDeletedTrue();
        long totalUsed = quotaRepository.sumTotalUsedBytes();
        long totalQuota = quotaRepository.sumTotalQuotaBytes();

        long failed24h = auditLogRepository.countByActionAndCreatedAtAfter(AuditAction.LOGIN_FAILURE, oneDayAgo);
        long failed7d = auditLogRepository.countByActionAndCreatedAtAfter(AuditAction.LOGIN_FAILURE, sevenDaysAgo);
        long unauthorized7d = auditLogRepository.countByActionAndCreatedAtAfter(AuditAction.UNAUTHORIZED_ACCESS, sevenDaysAgo);

        List<DailyTrendDto> dailyUploads = buildDailySeries(
                documentRepository.findUploadTimestampsSystemWide(sevenDaysAgo), 7);
        List<DailyTrendDto> dailyFailedLogins = buildDailySeries(
                auditLogRepository.findActionTimestampsSince(AuditAction.LOGIN_FAILURE, sevenDaysAgo), 7);

        List<CategoryStatDto> categoryDist = mapCategoryStats(documentRepository.aggregateByCategorySystemWide());

        List<UserStorageShareDto> userStorage = quotaRepository.findTopUsersByStorage().stream()
                .limit(10)
                .map(q -> new UserStorageShareDto(
                        q.getUser().getUserUuid(),
                        q.getUser().getFullName(),
                        q.getUser().getEmail(),
                        q.getUsedBytes(),
                        q.getQuotaBytes(),
                        FormatUtil.formatBytes(q.getUsedBytes()),
                        FormatUtil.formatBytes(q.getQuotaBytes()),
                        Math.round(q.getUsagePercentage() * 100.0) / 100.0
                )).toList();

        List<AuditAction> securityActions = List.of(
                AuditAction.LOGIN_FAILURE,
                AuditAction.LOGIN_LOCKED,
                AuditAction.UNAUTHORIZED_ACCESS,
                AuditAction.INTEGRITY_FAILURE,
                AuditAction.QUOTA_EXCEEDED,
                AuditAction.ADMIN_USER_STATUS_CHANGED,
                AuditAction.ADMIN_QUOTA_UPDATED
        );
        List<AuditLogDto> securityEvents = auditLogRepository
                .findRecentSecurityEvents(securityActions, PageRequest.of(0, 15))
                .stream().map(DtoMapper::toAuditLogDto).toList();

        return new AdminDashboardDto(
                totalUsers, activeUsers, disabledUsers,
                totalDocs, deletedDocs,
                totalUsed, totalQuota,
                FormatUtil.formatBytes(totalUsed),
                FormatUtil.formatBytes(totalQuota),
                failed24h, failed7d, unauthorized7d,
                dailyUploads, dailyFailedLogins,
                categoryDist, userStorage, securityEvents
        );
    }

    private List<CategoryStatDto> mapCategoryStats(List<Object[]> rawRows) {
        List<CategoryStatDto> stats = new ArrayList<>();
        for (Object[] row : rawRows) {
            DocumentCategory cat = (DocumentCategory) row[0];
            long count = ((Number) row[1]).longValue();
            long bytes = ((Number) row[2]).longValue();
            stats.add(new CategoryStatDto(cat.name(), cat.getLabel(), count, bytes, FormatUtil.formatBytes(bytes)));
        }
        return stats;
    }

    private List<DailyTrendDto> buildDailySeries(List<Instant> timestamps, int days) {
        Map<LocalDate, Long> counts = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (int i = days - 1; i >= 0; i--) {
            counts.put(today.minusDays(i), 0L);
        }
        for (Instant ts : timestamps) {
            LocalDate day = ts.atZone(ZoneOffset.UTC).toLocalDate();
            if (counts.containsKey(day)) {
                counts.put(day, counts.get(day) + 1);
            }
        }
        List<DailyTrendDto> series = new ArrayList<>();
        counts.forEach((d, c) -> series.add(new DailyTrendDto(d.format(DATE_FMT), d.format(SHORT_LABEL_FMT), c)));
        return series;
    }
}
