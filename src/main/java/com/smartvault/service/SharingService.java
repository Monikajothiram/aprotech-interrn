package com.smartvault.service;

import com.smartvault.dto.ShareDocumentRequest;
import com.smartvault.dto.SharePermissionDto;
import com.smartvault.dto.UpdatePermissionRequest;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.Document;
import com.smartvault.entity.DocumentPermission;
import com.smartvault.entity.NotificationType;
import com.smartvault.entity.PermissionType;
import com.smartvault.entity.User;
import com.smartvault.exception.AccessDeniedVaultException;
import com.smartvault.exception.BadRequestException;
import com.smartvault.exception.ResourceNotFoundException;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.repository.DocumentPermissionRepository;
import com.smartvault.repository.DocumentRepository;
import com.smartvault.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class SharingService {

    private final DocumentRepository documentRepository;
    private final DocumentPermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public SharingService(DocumentRepository documentRepository,
                          DocumentPermissionRepository permissionRepository,
                          UserRepository userRepository,
                          NotificationService notificationService,
                          AuditLogService auditLogService) {
        this.documentRepository = documentRepository;
        this.permissionRepository = permissionRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public SharePermissionDto shareDocument(User owner,
                                            String documentUuid,
                                            ShareDocumentRequest req,
                                            HttpServletRequest httpRequest) {
        Document doc = documentRepository.findByDocumentUuid(documentUuid)
                .filter(d -> !d.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));

        // Only the document owner may share (recipients cannot reshare)
        if (!doc.getOwner().getId().equals(owner.getId())) {
            auditLogService.record(owner, AuditAction.UNAUTHORIZED_ACCESS, "DOCUMENT", documentUuid,
                    AuditResult.DENIED, "Non-owner attempted to share document.", httpRequest);
            throw new AccessDeniedVaultException("Only the document owner can share this document.");
        }

        if (req.getExpiresAt() != null && req.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("INVALID_EXPIRATION", "Expiration date must be in the future.");
        }

        String recipientEmail = req.getRecipientEmail().trim().toLowerCase();
        User recipient = userRepository.findByEmailIgnoreCase(recipientEmail)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Active user with email '" + recipientEmail + "' was not found."));

        if (recipient.getId().equals(owner.getId())) {
            throw new BadRequestException("INVALID_RECIPIENT", "You cannot share a document with yourself.");
        }

        Optional<DocumentPermission> existing = permissionRepository.findByDocumentIdAndSharedWithId(doc.getId(), recipient.getId());
        DocumentPermission permission;
        boolean isUpdate = existing.isPresent();
        if (isUpdate) {
            permission = existing.get();
            permission.setPermissionType(req.getPermissionType());
            permission.setExpiresAt(req.getExpiresAt());
            permission.setRevoked(false);
            permission.setRevokedAt(null);
        } else {
            permission = new DocumentPermission();
            permission.setDocument(doc);
            permission.setSharedBy(owner);
            permission.setSharedWith(recipient);
            permission.setPermissionType(req.getPermissionType());
            permission.setExpiresAt(req.getExpiresAt());
        }
        permission = permissionRepository.save(permission);

        notificationService.notifyUser(recipient,
                isUpdate ? NotificationType.SHARE_UPDATED : NotificationType.SHARE_GRANTED,
                isUpdate ? "Document Access Updated" : "Document Shared With You",
                owner.getFullName() + " granted you " + req.getPermissionType().name()
                        + " access to \"" + doc.getTitle() + "\".",
                "DOCUMENT", doc.getDocumentUuid());

        auditLogService.record(owner,
                isUpdate ? AuditAction.PERMISSION_UPDATED : AuditAction.DOCUMENT_SHARED,
                "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                (isUpdate ? "Updated" : "Shared") + " " + req.getPermissionType().name()
                        + " access for " + recipient.getEmail()
                        + (req.getExpiresAt() != null ? " (expires " + req.getExpiresAt() + ")" : " (no expiry)") + ".",
                httpRequest);

        return DtoMapper.toShareDto(permission);
    }

    @Transactional
    public SharePermissionDto updatePermission(User owner,
                                               String permissionUuid,
                                               UpdatePermissionRequest req,
                                               HttpServletRequest httpRequest) {
        DocumentPermission permission = permissionRepository.findByPermissionUuid(permissionUuid)
                .orElseThrow(() -> new ResourceNotFoundException("Sharing permission not found."));

        if (!permission.getDocument().getOwner().getId().equals(owner.getId())) {
            auditLogService.record(owner, AuditAction.UNAUTHORIZED_ACCESS, "PERMISSION", permissionUuid,
                    AuditResult.DENIED, "Non-owner attempted to modify sharing permission.", httpRequest);
            throw new AccessDeniedVaultException("Only the document owner can modify permissions.");
        }
        if (req.getExpiresAt() != null && req.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("INVALID_EXPIRATION", "Expiration date must be in the future.");
        }

        PermissionType oldType = permission.getPermissionType();
        permission.setPermissionType(req.getPermissionType());
        permission.setExpiresAt(req.getExpiresAt());
        permission.setRevoked(false);
        permission.setRevokedAt(null);
        permission = permissionRepository.save(permission);

        notificationService.notifyUser(permission.getSharedWith(), NotificationType.SHARE_UPDATED,
                "Sharing Permission Updated",
                owner.getFullName() + " updated your permission on \""
                        + permission.getDocument().getTitle() + "\" to " + req.getPermissionType().name() + ".",
                "DOCUMENT", permission.getDocument().getDocumentUuid());

        auditLogService.record(owner, AuditAction.PERMISSION_UPDATED, "DOCUMENT",
                permission.getDocument().getDocumentUuid(), AuditResult.SUCCESS,
                "Changed permission for " + permission.getSharedWith().getEmail()
                        + " from " + oldType.name() + " to " + req.getPermissionType().name() + ".",
                httpRequest);

        return DtoMapper.toShareDto(permission);
    }

    @Transactional
    public void revokePermission(User owner, String permissionUuid, HttpServletRequest httpRequest) {
        DocumentPermission permission = permissionRepository.findByPermissionUuid(permissionUuid)
                .orElseThrow(() -> new ResourceNotFoundException("Sharing permission not found."));

        if (!permission.getDocument().getOwner().getId().equals(owner.getId())) {
            auditLogService.record(owner, AuditAction.UNAUTHORIZED_ACCESS, "PERMISSION", permissionUuid,
                    AuditResult.DENIED, "Non-owner attempted to revoke sharing permission.", httpRequest);
            throw new AccessDeniedVaultException("Only the document owner can revoke permissions.");
        }

        permission.setRevoked(true);
        permission.setRevokedAt(Instant.now());
        permissionRepository.save(permission);

        notificationService.notifyUser(permission.getSharedWith(), NotificationType.SHARE_REVOKED,
                "Document Access Revoked",
                owner.getFullName() + " revoked your access to \"" + permission.getDocument().getTitle() + "\".",
                "DOCUMENT", permission.getDocument().getDocumentUuid());

        auditLogService.record(owner, AuditAction.PERMISSION_REVOKED, "DOCUMENT",
                permission.getDocument().getDocumentUuid(), AuditResult.SUCCESS,
                "Revoked access for " + permission.getSharedWith().getEmail() + ".",
                httpRequest);
    }

    @Transactional(readOnly = true)
    public List<SharePermissionDto> listSharedWithMe(Long userId) {
        return permissionRepository.findActiveSharedWithUser(userId, Instant.now()).stream()
                .map(DtoMapper::toShareDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SharePermissionDto> listSharedByMe(Long userId) {
        return permissionRepository.findSharedByUser(userId).stream()
                .map(DtoMapper::toShareDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SharePermissionDto> listDocumentPermissions(User owner, String documentUuid) {
        Document doc = documentRepository.findByDocumentUuid(documentUuid)
                .filter(d -> !d.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));
        if (!doc.getOwner().getId().equals(owner.getId())) {
            throw new AccessDeniedVaultException("Only the document owner can view sharing permissions.");
        }
        return permissionRepository.findByDocumentId(doc.getId()).stream()
                .map(DtoMapper::toShareDto)
                .toList();
    }
}
