package com.smartvault.service;

import com.smartvault.config.StorageProperties;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.NotificationType;
import com.smartvault.entity.StorageQuota;
import com.smartvault.entity.User;
import com.smartvault.exception.QuotaExceededException;
import com.smartvault.exception.ResourceNotFoundException;
import com.smartvault.repository.StorageQuotaRepository;
import com.smartvault.util.FormatUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StorageQuotaService {

    private final StorageQuotaRepository quotaRepository;
    private final StorageProperties storageProperties;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public StorageQuotaService(StorageQuotaRepository quotaRepository,
                               StorageProperties storageProperties,
                               NotificationService notificationService,
                               AuditLogService auditLogService) {
        this.quotaRepository = quotaRepository;
        this.storageProperties = storageProperties;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public StorageQuota getOrCreateQuota(User user) {
        return quotaRepository.findByUserId(user.getId())
                .orElseGet(() -> quotaRepository.save(new StorageQuota(user, storageProperties.getDefaultQuotaBytes())));
    }

    /**
     * Acquires a pessimistic database write lock on the user's quota row before checking
     * and reserving bytes, ensuring concurrent uploads cannot bypass storage quotas.
     */
    @Transactional
    public StorageQuota lockAndReserve(User user, long additionalBytes, HttpServletRequest request) {
        StorageQuota quota = quotaRepository.findByUserIdForUpdate(user.getId())
                .orElseGet(() -> {
                    StorageQuota created = quotaRepository.saveAndFlush(
                            new StorageQuota(user, storageProperties.getDefaultQuotaBytes()));
                    return quotaRepository.findByUserIdForUpdate(user.getId()).orElse(created);
                });

        long projected = quota.getUsedBytes() + additionalBytes;
        if (projected > quota.getQuotaBytes()) {
            auditLogService.record(user, AuditAction.QUOTA_EXCEEDED, "STORAGE_QUOTA", user.getUserUuid(),
                    AuditResult.DENIED,
                    "Upload rejected: required " + FormatUtil.formatBytes(additionalBytes)
                            + " exceeds remaining quota " + FormatUtil.formatBytes(quota.getRemainingBytes()) + ".",
                    request);
            throw new QuotaExceededException(
                    "Storage quota exceeded. Remaining available space: "
                            + FormatUtil.formatBytes(quota.getRemainingBytes()) + ".");
        }

        quota.setUsedBytes(projected);
        double pct = quota.getUsagePercentage();
        if (pct >= 95.0 && quota.getLastNotifiedThreshold() < 95) {
            quota.setLastNotifiedThreshold(95);
            notificationService.notifyUser(user, NotificationType.STORAGE_CRITICAL,
                    "Storage Almost Full (" + Math.round(pct) + "%)",
                    "You have used " + FormatUtil.formatBytes(quota.getUsedBytes())
                            + " of your " + FormatUtil.formatBytes(quota.getQuotaBytes())
                            + " quota. Permanently delete unused files from Recycle Bin to free space.",
                    "STORAGE_QUOTA", user.getUserUuid());
        } else if (pct >= 80.0 && quota.getLastNotifiedThreshold() < 80) {
            quota.setLastNotifiedThreshold(80);
            notificationService.notifyUser(user, NotificationType.STORAGE_WARNING,
                    "Storage Usage Warning (" + Math.round(pct) + "%)",
                    "You have used " + FormatUtil.formatBytes(quota.getUsedBytes())
                            + " of your " + FormatUtil.formatBytes(quota.getQuotaBytes())
                            + " storage quota.",
                    "STORAGE_QUOTA", user.getUserUuid());
        }

        return quotaRepository.save(quota);
    }

    @Transactional
    public void release(User user, long freedBytes) {
        if (freedBytes <= 0) {
            return;
        }
        quotaRepository.findByUserIdForUpdate(user.getId()).ifPresent(quota -> {
            long updated = Math.max(0L, quota.getUsedBytes() - freedBytes);
            quota.setUsedBytes(updated);
            double pct = quota.getUsagePercentage();
            if (pct < 80.0) {
                quota.setLastNotifiedThreshold(0);
            } else if (pct < 95.0 && quota.getLastNotifiedThreshold() >= 95) {
                quota.setLastNotifiedThreshold(80);
            }
            quotaRepository.save(quota);
        });
    }

    @Transactional
    public StorageQuota updateQuota(User targetUser, long newQuotaBytes, User admin, HttpServletRequest request) {
        StorageQuota quota = quotaRepository.findByUserIdForUpdate(targetUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Storage quota record not found for user."));
        long oldQuota = quota.getQuotaBytes();
        quota.setQuotaBytes(newQuotaBytes);
        if (quota.getUsagePercentage() < 80.0) {
            quota.setLastNotifiedThreshold(0);
        }
        StorageQuota saved = quotaRepository.save(quota);

        notificationService.notifyUser(targetUser, NotificationType.QUOTA_UPDATED,
                "Storage Quota Updated",
                "An administrator updated your storage quota from " + FormatUtil.formatBytes(oldQuota)
                        + " to " + FormatUtil.formatBytes(newQuotaBytes) + ".",
                "STORAGE_QUOTA", targetUser.getUserUuid());

        auditLogService.record(admin, AuditAction.ADMIN_QUOTA_UPDATED, "USER", targetUser.getUserUuid(),
                AuditResult.SUCCESS,
                "Updated storage quota for " + targetUser.getEmail() + " from "
                        + FormatUtil.formatBytes(oldQuota) + " to " + FormatUtil.formatBytes(newQuotaBytes) + ".",
                request);
        return saved;
    }
}
