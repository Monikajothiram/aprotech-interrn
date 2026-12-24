package com.smartvault.mapper;

import com.smartvault.dto.*;
import com.smartvault.entity.*;
import com.smartvault.util.FileValidationUtil;
import com.smartvault.util.FormatUtil;
import org.springframework.data.domain.Page;

import java.util.List;

public final class DtoMapper {

    private DtoMapper() {
    }

    public static UserDto toUserDto(User user, StorageQuota quota, UserPreference pref) {
        long quotaBytes = quota != null ? quota.getQuotaBytes() : 0L;
        long usedBytes = quota != null ? quota.getUsedBytes() : 0L;
        double pct = quota != null ? quota.getUsagePercentage() : 0.0;
        List<String> roles = user.getRoles().stream()
                .map(r -> r.getName().name())
                .sorted()
                .toList();
        return new UserDto(
                user.getUserUuid(),
                user.getEmail(),
                user.getFullName(),
                user.isActive(),
                roles,
                quotaBytes,
                usedBytes,
                FormatUtil.formatBytes(quotaBytes),
                FormatUtil.formatBytes(usedBytes),
                Math.round(pct * 100.0) / 100.0,
                pref != null ? pref.getTheme() : "light",
                pref != null ? pref.getTimezone() : "UTC",
                pref != null ? pref.getDefaultView() : "list",
                pref != null ? pref.getItemsPerPage() : 20,
                user.getLastLoginAt(),
                user.getCreatedAt()
        );
    }

    public static FolderDto toFolderDto(Folder folder) {
        Folder parent = folder.getParent();
        return new FolderDto(
                folder.getFolderUuid(),
                folder.getName(),
                parent != null ? parent.getFolderUuid() : null,
                parent != null ? parent.getName() : null,
                folder.isDeleted(),
                folder.getDeletedAt(),
                folder.getCreatedAt(),
                folder.getUpdatedAt()
        );
    }

    public static DocumentDto toDocumentDto(Document doc, String accessLevel) {
        Folder folder = doc.getFolder();
        User owner = doc.getOwner();
        return new DocumentDto(
                doc.getDocumentUuid(),
                doc.getTitle(),
                doc.getOriginalFilename(),
                doc.getFileExtension(),
                doc.getMimeType(),
                doc.getCategory().name(),
                doc.getCategory().getLabel(),
                doc.getCurrentSizeBytes(),
                doc.getTotalVersionsSizeBytes(),
                FormatUtil.formatBytes(doc.getCurrentSizeBytes()),
                FormatUtil.formatBytes(doc.getTotalVersionsSizeBytes()),
                doc.getCurrentVersionNumber(),
                owner.getUserUuid(),
                owner.getFullName(),
                owner.getEmail(),
                folder != null ? folder.getFolderUuid() : null,
                folder != null ? folder.getName() : null,
                doc.isFavorite(),
                doc.isDeleted(),
                FileValidationUtil.isPreviewSupported(doc.getFileExtension()),
                accessLevel,
                doc.getDeletedAt(),
                doc.getLastAccessedAt(),
                doc.getCreatedAt(),
                doc.getUpdatedAt()
        );
    }

    public static DocumentVersionDto toVersionDto(DocumentVersion v) {
        User uploader = v.getUploadedBy();
        return new DocumentVersionDto(
                v.getVersionUuid(),
                v.getVersionNumber(),
                v.getOriginalFilename(),
                v.getMimeType(),
                v.getFileSizeBytes(),
                v.getEncryptedSizeBytes(),
                FormatUtil.formatBytes(v.getFileSizeBytes()),
                v.getSha256Checksum(),
                v.getEncryptionAlgorithm(),
                v.getMasterKeyVersion(),
                v.getChangeDescription(),
                v.getRestoredFromVersion(),
                uploader.getFullName(),
                uploader.getEmail(),
                v.getCreatedAt()
        );
    }

    public static SharePermissionDto toShareDto(DocumentPermission p) {
        Document doc = p.getDocument();
        User by = p.getSharedBy();
        User with = p.getSharedWith();
        return new SharePermissionDto(
                p.getPermissionUuid(),
                doc.getDocumentUuid(),
                doc.getTitle(),
                doc.getOriginalFilename(),
                doc.getFileExtension(),
                doc.getCategory().name(),
                doc.getCurrentSizeBytes(),
                FormatUtil.formatBytes(doc.getCurrentSizeBytes()),
                FileValidationUtil.isPreviewSupported(doc.getFileExtension()),
                by.getFullName(),
                by.getEmail(),
                with.getUserUuid(),
                with.getFullName(),
                with.getEmail(),
                p.getPermissionType().name(),
                p.getExpiresAt(),
                p.isRevoked(),
                p.isExpired(),
                p.isActive(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }

    public static NotificationDto toNotificationDto(Notification n) {
        return new NotificationDto(
                n.getNotificationUuid(),
                n.getType().name(),
                n.getTitle(),
                n.getMessage(),
                n.getResourceType(),
                n.getResourceUuid(),
                n.isRead(),
                n.getReadAt(),
                n.getCreatedAt()
        );
    }

    public static AuditLogDto toAuditLogDto(AuditLog log) {
        return new AuditLogDto(
                log.getEventUuid(),
                log.getUserId(),
                log.getUserEmail(),
                log.getAction().name(),
                log.getResourceType(),
                log.getResourceId(),
                log.getResult().name(),
                log.getDescription(),
                log.getIpAddress(),
                log.getCreatedAt()
        );
    }

    public static <E, D> PagedResponse<D> toPagedResponse(Page<E> page, List<D> content) {
        return new PagedResponse<>(
                content,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast()
        );
    }
}
