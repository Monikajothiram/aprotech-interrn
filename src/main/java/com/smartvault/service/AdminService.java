package com.smartvault.service;

import com.smartvault.dto.DocumentDto;
import com.smartvault.dto.UserDto;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.Document;
import com.smartvault.entity.NotificationType;
import com.smartvault.entity.StorageQuota;
import com.smartvault.entity.User;
import com.smartvault.entity.UserPreference;
import com.smartvault.exception.BadRequestException;
import com.smartvault.exception.ResourceNotFoundException;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.repository.DocumentRepository;
import com.smartvault.repository.StorageQuotaRepository;
import com.smartvault.repository.UserPreferenceRepository;
import com.smartvault.repository.UserRepository;
import com.smartvault.security.SmartVaultUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminService {

    private final UserRepository userRepository;
    private final StorageQuotaRepository quotaRepository;
    private final UserPreferenceRepository preferenceRepository;
    private final DocumentRepository documentRepository;
    private final StorageQuotaService quotaService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final SessionRegistry sessionRegistry;

    public AdminService(UserRepository userRepository,
                        StorageQuotaRepository quotaRepository,
                        UserPreferenceRepository preferenceRepository,
                        DocumentRepository documentRepository,
                        StorageQuotaService quotaService,
                        NotificationService notificationService,
                        AuditLogService auditLogService,
                        SessionRegistry sessionRegistry) {
        this.userRepository = userRepository;
        this.quotaRepository = quotaRepository;
        this.preferenceRepository = preferenceRepository;
        this.documentRepository = documentRepository;
        this.quotaService = quotaService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.sessionRegistry = sessionRegistry;
    }

    @Transactional(readOnly = true)
    public Page<UserDto> listUsers(String query, Boolean active, Pageable pageable) {
        String cleanQuery = (query != null && !query.isBlank()) ? query.trim() : null;
        return userRepository.searchUsers(cleanQuery, active, pageable)
                .map(u -> {
                    StorageQuota q = quotaRepository.findByUserId(u.getId()).orElse(null);
                    UserPreference p = preferenceRepository.findByUserId(u.getId()).orElse(null);
                    return DtoMapper.toUserDto(u, q, p);
                });
    }

    @Transactional
    public UserDto setUserActiveStatus(User admin, String targetUserUuid, boolean active, HttpServletRequest request) {
        User target = userRepository.findByUserUuid(targetUserUuid)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        if (target.getId().equals(admin.getId()) && !active) {
            throw new BadRequestException("SELF_DEACTIVATION", "You cannot deactivate your own administrator account.");
        }

        target.setActive(active);
        if (active) {
            target.setFailedLoginAttempts(0);
            target.setLockedUntil(null);
        }
        target = userRepository.save(target);

        if (!active) {
            expireAllSessionsForUser(target.getId());
        }

        notificationService.notifyUser(target, NotificationType.ACCOUNT_STATUS,
                active ? "Account Activated" : "Account Deactivated",
                active ? "Your SmartVault account has been reactivated by an administrator."
                       : "Your SmartVault account has been deactivated by an administrator.",
                "USER", target.getUserUuid());

        auditLogService.record(admin, AuditAction.ADMIN_USER_STATUS_CHANGED, "USER", target.getUserUuid(),
                AuditResult.SUCCESS,
                (active ? "Activated" : "Deactivated") + " user account '" + target.getEmail() + "'.",
                request);

        StorageQuota q = quotaRepository.findByUserId(target.getId()).orElse(null);
        UserPreference p = preferenceRepository.findByUserId(target.getId()).orElse(null);
        return DtoMapper.toUserDto(target, q, p);
    }

    @Transactional
    public UserDto updateUserQuota(User admin, String targetUserUuid, long quotaBytes, HttpServletRequest request) {
        User target = userRepository.findByUserUuid(targetUserUuid)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        StorageQuota updated = quotaService.updateQuota(target, quotaBytes, admin, request);
        UserPreference p = preferenceRepository.findByUserId(target.getId()).orElse(null);
        return DtoMapper.toUserDto(target, updated, p);
    }

    /**
     * Returns document metadata only. Administrators cannot access private document contents
     * or encryption keys through this endpoint.
     */
    @Transactional(readOnly = true)
    public Page<DocumentDto> listDocumentMetadata(String query, Pageable pageable) {
        String cleanQuery = (query != null && !query.isBlank()) ? query.trim() : null;
        Page<Document> docs = documentRepository.searchMetadataForAdmin(cleanQuery, pageable);
        return docs.map(d -> DtoMapper.toDocumentDto(d, "METADATA_ONLY"));
    }

    private void expireAllSessionsForUser(Long userId) {
        List<Object> principals = sessionRegistry.getAllPrincipals();
        for (Object principal : principals) {
            if (principal instanceof SmartVaultUserDetails details && details.getId().equals(userId)) {
                for (SessionInformation info : sessionRegistry.getAllSessions(principal, false)) {
                    info.expireNow();
                }
            }
        }
    }
}
