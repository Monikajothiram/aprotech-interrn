package com.smartvault.service;

import com.smartvault.config.StorageProperties;
import com.smartvault.dto.DocumentDto;
import com.smartvault.dto.DocumentVersionDto;
import com.smartvault.encryption.AesGcmEncryptionService;
import com.smartvault.encryption.EncryptedPayload;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.Document;
import com.smartvault.entity.DocumentCategory;
import com.smartvault.entity.DocumentPermission;
import com.smartvault.entity.DocumentVersion;
import com.smartvault.entity.Folder;
import com.smartvault.entity.PermissionType;
import com.smartvault.entity.User;
import com.smartvault.exception.AccessDeniedVaultException;
import com.smartvault.exception.BadRequestException;
import com.smartvault.exception.IntegrityVerificationException;
import com.smartvault.exception.ResourceNotFoundException;
import com.smartvault.exception.SmartVaultException;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.repository.DocumentPermissionRepository;
import com.smartvault.repository.DocumentRepository;
import com.smartvault.repository.DocumentVersionRepository;
import com.smartvault.storage.FileStorageService;
import com.smartvault.util.FileValidationUtil;
import com.smartvault.util.FormatUtil;
import com.smartvault.util.RequestMetadataUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class DocumentService {

    public record DecryptedDocumentContent(
            byte[] data,
            String filename,
            String mimeType,
            String extension,
            String sha256Checksum,
            int versionNumber
    ) {
    }

    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository versionRepository;
    private final DocumentPermissionRepository permissionRepository;
    private final FolderService folderService;
    private final StorageQuotaService quotaService;
    private final AesGcmEncryptionService encryptionService;
    private final FileStorageService storageService;
    private final StorageProperties storageProperties;
    private final AuditLogService auditLogService;

    public DocumentService(DocumentRepository documentRepository,
                           DocumentVersionRepository versionRepository,
                           DocumentPermissionRepository permissionRepository,
                           FolderService folderService,
                           StorageQuotaService quotaService,
                           AesGcmEncryptionService encryptionService,
                           FileStorageService storageService,
                           StorageProperties storageProperties,
                           AuditLogService auditLogService) {
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.permissionRepository = permissionRepository;
        this.folderService = folderService;
        this.quotaService = quotaService;
        this.encryptionService = encryptionService;
        this.storageService = storageService;
        this.storageProperties = storageProperties;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public DocumentDto uploadDocument(User owner,
                                      MultipartFile file,
                                      String folderUuid,
                                      String customTitle,
                                      HttpServletRequest request) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("EMPTY_FILE", "Please select a non-empty file to upload.");
        }
        if (file.getSize() > storageProperties.getMaxFileSizeBytes()) {
            throw new BadRequestException("FILE_TOO_LARGE",
                    "File exceeds maximum allowed upload size of "
                            + FormatUtil.formatBytes(storageProperties.getMaxFileSizeBytes()) + ".");
        }

        byte[] plaintext = readBytesSafely(file);
        FileValidationUtil.ValidatedFile validated = FileValidationUtil.validateAndInspect(
                file.getOriginalFilename(),
                file.getContentType(),
                plaintext,
                storageProperties.getMaxFileSizeBytes());

        Folder folder = null;
        if (folderUuid != null && !folderUuid.isBlank()) {
            folder = folderService.requireOwnedActiveFolder(owner.getId(), folderUuid);
        }

        // Lock quota row pessimistically to prevent concurrent quota bypass
        quotaService.lockAndReserve(owner, plaintext.length, request);

        String docUuid = UUID.randomUUID().toString();
        String versionUuid = UUID.randomUUID().toString();
        int versionNumber = 1;

        EncryptedPayload encrypted = encryptionService.encrypt(plaintext, docUuid, versionUuid, versionNumber);
        String storagePath = storageService.generateStorageRelativePath(versionUuid);
        storageService.writeEncryptedBytes(storagePath, encrypted.ciphertext());
        registerRollbackFileCleanup(storagePath);

        String title = (customTitle != null && !customTitle.isBlank())
                ? RequestMetadataUtil.sanitize(customTitle, 200)
                : stripExtension(validated.safeFilename());

        Document doc = new Document();
        doc.setDocumentUuid(docUuid);
        doc.setTitle(title);
        doc.setOriginalFilename(validated.safeFilename());
        doc.setFileExtension(validated.extension());
        doc.setMimeType(validated.canonicalMimeType());
        doc.setCategory(DocumentCategory.fromExtension(validated.extension()));
        doc.setCurrentSizeBytes(plaintext.length);
        doc.setTotalVersionsSizeBytes(plaintext.length);
        doc.setCurrentVersionNumber(versionNumber);
        doc.setOwner(owner);
        doc.setFolder(folder);
        doc = documentRepository.save(doc);

        DocumentVersion version = buildVersionEntity(doc, versionUuid, versionNumber, validated,
                plaintext.length, encrypted, storagePath, "Initial upload", null, owner);
        versionRepository.save(version);

        auditLogService.record(owner, AuditAction.FILE_UPLOADED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                "Uploaded and encrypted '" + validated.safeFilename() + "' (" + FormatUtil.formatBytes(plaintext.length) + ", v1).",
                request);

        return DtoMapper.toDocumentDto(doc, "OWNER");
    }

    @Transactional
    public DocumentVersionDto uploadNewVersion(User owner,
                                               String documentUuid,
                                               MultipartFile file,
                                               String changeDescription,
                                               HttpServletRequest request) {
        Document doc = requireOwnedActiveDocument(owner, documentUuid, request);
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("EMPTY_FILE", "Please select a non-empty file.");
        }
        if (file.getSize() > storageProperties.getMaxFileSizeBytes()) {
            throw new BadRequestException("FILE_TOO_LARGE",
                    "File exceeds maximum allowed upload size of "
                            + FormatUtil.formatBytes(storageProperties.getMaxFileSizeBytes()) + ".");
        }

        byte[] plaintext = readBytesSafely(file);
        FileValidationUtil.ValidatedFile validated = FileValidationUtil.validateAndInspect(
                file.getOriginalFilename(),
                file.getContentType(),
                plaintext,
                storageProperties.getMaxFileSizeBytes());

        quotaService.lockAndReserve(owner, plaintext.length, request);

        int nextVersionNumber = doc.getCurrentVersionNumber() + 1;
        String versionUuid = UUID.randomUUID().toString();

        EncryptedPayload encrypted = encryptionService.encrypt(plaintext, doc.getDocumentUuid(), versionUuid, nextVersionNumber);
        String storagePath = storageService.generateStorageRelativePath(versionUuid);
        storageService.writeEncryptedBytes(storagePath, encrypted.ciphertext());
        registerRollbackFileCleanup(storagePath);

        String description = (changeDescription != null && !changeDescription.isBlank())
                ? RequestMetadataUtil.sanitize(changeDescription, 500)
                : "Uploaded version " + nextVersionNumber;

        DocumentVersion version = buildVersionEntity(doc, versionUuid, nextVersionNumber, validated,
                plaintext.length, encrypted, storagePath, description, null, owner);
        version = versionRepository.save(version);

        doc.setOriginalFilename(validated.safeFilename());
        doc.setFileExtension(validated.extension());
        doc.setMimeType(validated.canonicalMimeType());
        doc.setCategory(DocumentCategory.fromExtension(validated.extension()));
        doc.setCurrentSizeBytes(plaintext.length);
        doc.setTotalVersionsSizeBytes(doc.getTotalVersionsSizeBytes() + plaintext.length);
        doc.setCurrentVersionNumber(nextVersionNumber);
        documentRepository.save(doc);

        auditLogService.record(owner, AuditAction.VERSION_UPLOADED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                "Uploaded version v" + nextVersionNumber + " of '" + doc.getTitle() + "' ("
                        + FormatUtil.formatBytes(plaintext.length) + ").",
                request);

        return DtoMapper.toVersionDto(version);
    }

    /**
     * Restores a previous version by decrypting it, verifying its integrity, and storing it
     * as a brand-new independently encrypted current version (preserving full history).
     */
    @Transactional
    public DocumentVersionDto restoreVersion(User owner,
                                             String documentUuid,
                                             int targetVersionNumber,
                                             HttpServletRequest request) {
        Document doc = requireOwnedActiveDocument(owner, documentUuid, request);
        DocumentVersion target = versionRepository.findByDocumentIdAndVersionNumber(doc.getId(), targetVersionNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Version v" + targetVersionNumber + " not found."));

        // Decrypt and verify integrity of source version
        byte[] plaintext = decryptVersionSafely(owner, doc, target, request);

        quotaService.lockAndReserve(owner, plaintext.length, request);

        int newVersionNumber = doc.getCurrentVersionNumber() + 1;
        String newVersionUuid = UUID.randomUUID().toString();
        EncryptedPayload encrypted = encryptionService.encrypt(plaintext, doc.getDocumentUuid(), newVersionUuid, newVersionNumber);
        String storagePath = storageService.generateStorageRelativePath(newVersionUuid);
        storageService.writeEncryptedBytes(storagePath, encrypted.ciphertext());
        registerRollbackFileCleanup(storagePath);

        String ext = extractExtension(target.getOriginalFilename());
        FileValidationUtil.ValidatedFile meta = new FileValidationUtil.ValidatedFile(
                target.getOriginalFilename(), ext, target.getMimeType());

        DocumentVersion restored = buildVersionEntity(
                doc, newVersionUuid, newVersionNumber, meta,
                plaintext.length, encrypted, storagePath,
                "Restored from version v" + targetVersionNumber, targetVersionNumber, owner);
        restored = versionRepository.save(restored);

        doc.setOriginalFilename(target.getOriginalFilename());
        doc.setFileExtension(ext);
        doc.setMimeType(target.getMimeType());
        doc.setCategory(DocumentCategory.fromExtension(ext));
        doc.setCurrentSizeBytes(plaintext.length);
        doc.setTotalVersionsSizeBytes(doc.getTotalVersionsSizeBytes() + plaintext.length);
        doc.setCurrentVersionNumber(newVersionNumber);
        documentRepository.save(doc);

        auditLogService.record(owner, AuditAction.VERSION_RESTORED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                "Restored v" + targetVersionNumber + " as new current version v" + newVersionNumber
                        + " for '" + doc.getTitle() + "'.",
                request);

        return DtoMapper.toVersionDto(restored);
    }

    @Transactional
    public DecryptedDocumentContent downloadCurrentDocument(User requester, String documentUuid, HttpServletRequest request) {
        Document doc = requireActiveDocumentWithAccess(requester, documentUuid, PermissionType.DOWNLOAD, request);
        DocumentVersion version = versionRepository.findByDocumentIdAndVersionNumber(doc.getId(), doc.getCurrentVersionNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Current document version not found."));

        byte[] plaintext = decryptVersionSafely(requester, doc, version, request);
        doc.setLastAccessedAt(Instant.now());
        documentRepository.save(doc);

        auditLogService.record(requester, AuditAction.FILE_DOWNLOADED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                "Downloaded '" + version.getOriginalFilename() + "' (v" + version.getVersionNumber() + ").",
                request);

        return new DecryptedDocumentContent(
                plaintext,
                version.getOriginalFilename(),
                version.getMimeType(),
                extractExtension(version.getOriginalFilename()),
                version.getSha256Checksum(),
                version.getVersionNumber()
        );
    }

    @Transactional
    public DecryptedDocumentContent downloadVersion(User requester,
                                                    String documentUuid,
                                                    int versionNumber,
                                                    HttpServletRequest request) {
        Document doc = requireOwnedActiveDocument(requester, documentUuid, request);
        DocumentVersion version = versionRepository.findByDocumentIdAndVersionNumber(doc.getId(), versionNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Document version v" + versionNumber + " not found."));

        byte[] plaintext = decryptVersionSafely(requester, doc, version, request);
        doc.setLastAccessedAt(Instant.now());
        documentRepository.save(doc);

        auditLogService.record(requester, AuditAction.VERSION_DOWNLOADED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                "Downloaded version v" + versionNumber + " of '" + doc.getTitle() + "'.",
                request);

        return new DecryptedDocumentContent(
                plaintext,
                version.getOriginalFilename(),
                version.getMimeType(),
                extractExtension(version.getOriginalFilename()),
                version.getSha256Checksum(),
                version.getVersionNumber()
        );
    }

    @Transactional
    public DecryptedDocumentContent previewDocument(User requester, String documentUuid, HttpServletRequest request) {
        Document doc = requireActiveDocumentWithAccess(requester, documentUuid, PermissionType.VIEW, request);
        if (!FileValidationUtil.isPreviewSupported(doc.getFileExtension())) {
            throw new BadRequestException("PREVIEW_UNSUPPORTED",
                    "Inline preview is not available for '." + doc.getFileExtension() + "' files.");
        }
        DocumentVersion version = versionRepository.findByDocumentIdAndVersionNumber(doc.getId(), doc.getCurrentVersionNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Current document version not found."));

        byte[] plaintext = decryptVersionSafely(requester, doc, version, request);
        doc.setLastAccessedAt(Instant.now());
        documentRepository.save(doc);

        auditLogService.record(requester, AuditAction.DOCUMENT_PREVIEWED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                "Previewed '" + doc.getTitle() + "' (v" + version.getVersionNumber() + ").",
                request);

        return new DecryptedDocumentContent(
                plaintext,
                version.getOriginalFilename(),
                version.getMimeType(),
                doc.getFileExtension(),
                version.getSha256Checksum(),
                version.getVersionNumber()
        );
    }

    @Transactional(readOnly = true)
    public DocumentDto getDocumentMetadata(User requester, String documentUuid, HttpServletRequest request) {
        Document doc = requireActiveDocumentWithAccess(requester, documentUuid, PermissionType.VIEW, request);
        String access = doc.getOwner().getId().equals(requester.getId()) ? "OWNER" : resolveSharedPermission(requester, doc);
        return DtoMapper.toDocumentDto(doc, access);
    }

    @Transactional(readOnly = true)
    public Page<DocumentDto> searchOwnedDocuments(Long ownerId,
                                                  boolean hasFolderFilter,
                                                  String folderUuid,
                                                  String query,
                                                  DocumentCategory category,
                                                  boolean favoriteOnly,
                                                  Instant fromDate,
                                                  Instant toDate,
                                                  Pageable pageable) {
        Long folderId = null;
        if (hasFolderFilter && folderUuid != null && !folderUuid.isBlank()) {
            Folder folder = folderService.requireOwnedActiveFolder(ownerId, folderUuid);
            folderId = folder.getId();
        }
        String cleanQuery = (query != null && !query.isBlank()) ? query.trim() : null;
        Page<Document> page = documentRepository.searchOwnedDocuments(
                ownerId, hasFolderFilter, folderId, cleanQuery, category, favoriteOnly, fromDate, toDate, pageable);
        return page.map(d -> DtoMapper.toDocumentDto(d, "OWNER"));
    }

    @Transactional(readOnly = true)
    public List<DocumentDto> getRecentDocuments(Long ownerId) {
        return documentRepository.findTop10ByOwnerIdAndDeletedFalseOrderByCreatedAtDesc(ownerId).stream()
                .map(d -> DtoMapper.toDocumentDto(d, "OWNER"))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DocumentDto> getRecentlyAccessedDocuments(Long ownerId) {
        return documentRepository.findTop10ByOwnerIdAndDeletedFalseAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(ownerId).stream()
                .map(d -> DtoMapper.toDocumentDto(d, "OWNER"))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DocumentVersionDto> getVersionHistory(User requester, String documentUuid, HttpServletRequest request) {
        Document doc = requireOwnedActiveDocument(requester, documentUuid, request);
        return versionRepository.findByDocumentIdOrderByVersionNumberDesc(doc.getId()).stream()
                .map(DtoMapper::toVersionDto)
                .toList();
    }

    @Transactional
    public DocumentDto renameDocument(User owner, String documentUuid, String rawTitle, HttpServletRequest request) {
        Document doc = requireOwnedActiveDocument(owner, documentUuid, request);
        String oldTitle = doc.getTitle();
        String newTitle = RequestMetadataUtil.sanitize(rawTitle, 200);
        if (newTitle.isEmpty()) {
            throw new BadRequestException("INVALID_TITLE", "Document title must not be empty.");
        }
        doc.setTitle(newTitle);
        doc = documentRepository.save(doc);
        auditLogService.record(owner, AuditAction.DOCUMENT_RENAMED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS, "Renamed document from '" + oldTitle + "' to '" + newTitle + "'.", request);
        return DtoMapper.toDocumentDto(doc, "OWNER");
    }

    @Transactional
    public DocumentDto moveDocument(User owner, String documentUuid, String targetFolderUuid, HttpServletRequest request) {
        Document doc = requireOwnedActiveDocument(owner, documentUuid, request);
        Folder target = null;
        if (targetFolderUuid != null && !targetFolderUuid.isBlank()) {
            target = folderService.requireOwnedActiveFolder(owner.getId(), targetFolderUuid);
        }
        doc.setFolder(target);
        doc = documentRepository.save(doc);
        auditLogService.record(owner, AuditAction.DOCUMENT_MOVED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                "Moved document '" + doc.getTitle() + "' to " + (target != null ? "'" + target.getName() + "'" : "root") + ".",
                request);
        return DtoMapper.toDocumentDto(doc, "OWNER");
    }

    @Transactional
    public DocumentDto toggleFavorite(User owner, String documentUuid, HttpServletRequest request) {
        Document doc = requireOwnedActiveDocument(owner, documentUuid, request);
        doc.setFavorite(!doc.isFavorite());
        doc = documentRepository.save(doc);
        auditLogService.record(owner, AuditAction.DOCUMENT_FAVORITED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS,
                (doc.isFavorite() ? "Added '" : "Removed '") + doc.getTitle() + (doc.isFavorite() ? "' to favorites." : "' from favorites."),
                request);
        return DtoMapper.toDocumentDto(doc, "OWNER");
    }

    @Transactional
    public void softDeleteDocument(User owner, String documentUuid, HttpServletRequest request) {
        Document doc = requireOwnedActiveDocument(owner, documentUuid, request);
        doc.setDeleted(true);
        doc.setDeletedAt(Instant.now());
        documentRepository.save(doc);
        auditLogService.record(owner, AuditAction.DOCUMENT_SOFT_DELETED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS, "Moved document '" + doc.getTitle() + "' to Recycle Bin.", request);
    }

    @Transactional(readOnly = true)
    public List<DocumentDto> listRecycleBinDocuments(Long ownerId) {
        return documentRepository.findByOwnerIdAndDeletedTrueOrderByDeletedAtDesc(ownerId).stream()
                .map(d -> DtoMapper.toDocumentDto(d, "OWNER"))
                .toList();
    }

    @Transactional
    public DocumentDto restoreDocument(User owner, String documentUuid, HttpServletRequest request) {
        Document doc = documentRepository.findByDocumentUuidAndOwnerId(documentUuid, owner.getId())
                .filter(Document::isDeleted)
                .orElseThrow(() -> new ResourceNotFoundException("Deleted document not found."));

        if (doc.getFolder() != null && doc.getFolder().isDeleted()) {
            doc.setFolder(null);
        }
        doc.setDeleted(false);
        doc.setDeletedAt(null);
        doc = documentRepository.save(doc);
        auditLogService.record(owner, AuditAction.DOCUMENT_RESTORED, "DOCUMENT", doc.getDocumentUuid(),
                AuditResult.SUCCESS, "Restored document '" + doc.getTitle() + "' from Recycle Bin.", request);
        return DtoMapper.toDocumentDto(doc, "OWNER");
    }

    @Transactional
    public void permanentDeleteDocument(User owner, String documentUuid, HttpServletRequest request) {
        Document doc = documentRepository.findByDocumentUuidAndOwnerId(documentUuid, owner.getId())
                .filter(Document::isDeleted)
                .orElseThrow(() -> new ResourceNotFoundException("Deleted document not found in Recycle Bin."));

        List<DocumentVersion> versions = versionRepository.findByDocumentIdOrderByVersionNumberDesc(doc.getId());
        List<String> paths = new ArrayList<>();
        long freedBytes = 0L;
        for (DocumentVersion v : versions) {
            paths.add(v.getStoragePath());
            freedBytes += v.getFileSizeBytes();
        }
        String title = doc.getTitle();
        permissionRepository.deleteByDocumentId(doc.getId());
        versionRepository.deleteAll(versions);
        documentRepository.delete(doc);
        documentRepository.flush();
        quotaService.release(owner, freedBytes);
        scheduleFileDeletionsAfterCommit(paths);

        auditLogService.record(owner, AuditAction.DOCUMENT_PERMANENT_DELETED, "DOCUMENT", documentUuid,
                AuditResult.SUCCESS,
                "Permanently deleted document '" + title + "' and " + versions.size()
                        + " version(s), freeing " + FormatUtil.formatBytes(freedBytes) + ".",
                request);
    }

    @Transactional
    public int emptyRecycleBin(User owner, HttpServletRequest request) {
        List<Document> deletedDocs = documentRepository.findByOwnerIdAndDeletedTrueOrderByDeletedAtDesc(owner.getId());
        List<String> paths = new ArrayList<>();
        long freedBytes = 0L;
        for (Document doc : deletedDocs) {
            List<DocumentVersion> versions = versionRepository.findByDocumentIdOrderByVersionNumberDesc(doc.getId());
            for (DocumentVersion v : versions) {
                paths.add(v.getStoragePath());
                freedBytes += v.getFileSizeBytes();
            }
            permissionRepository.deleteByDocumentId(doc.getId());
            versionRepository.deleteAll(versions);
            documentRepository.delete(doc);
        }
        documentRepository.flush();
        if (freedBytes > 0) {
            quotaService.release(owner, freedBytes);
        }
        scheduleFileDeletionsAfterCommit(paths);

        auditLogService.record(owner, AuditAction.RECYCLE_BIN_EMPTIED, "RECYCLE_BIN", owner.getUserUuid(),
                AuditResult.SUCCESS,
                "Emptied Recycle Bin: permanently removed " + deletedDocs.size()
                        + " document(s), freeing " + FormatUtil.formatBytes(freedBytes) + ".",
                request);
        return deletedDocs.size();
    }

    private Document requireOwnedActiveDocument(User requester, String documentUuid, HttpServletRequest request) {
        Document doc = documentRepository.findByDocumentUuid(documentUuid)
                .filter(d -> !d.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));
        if (!doc.getOwner().getId().equals(requester.getId())) {
            auditLogService.record(requester, AuditAction.UNAUTHORIZED_ACCESS, "DOCUMENT", documentUuid,
                    AuditResult.DENIED, "Unauthorized attempt to access or modify another user's document.", request);
            throw new AccessDeniedVaultException("You do not have permission to access this document.");
        }
        return doc;
    }

    /**
     * Strict access enforcement: only the owner OR a recipient with a valid, non-expired,
     * non-revoked share permission of sufficient level may access document content.
     * Administrators do NOT have automatic access to private document contents.
     */
    private Document requireActiveDocumentWithAccess(User requester,
                                                     String documentUuid,
                                                     PermissionType required,
                                                     HttpServletRequest request) {
        Document doc = documentRepository.findByDocumentUuid(documentUuid)
                .filter(d -> !d.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Document not found."));

        if (doc.getOwner().getId().equals(requester.getId())) {
            return doc;
        }

        Optional<DocumentPermission> optPerm = permissionRepository
                .findByDocumentIdAndSharedWithId(doc.getId(), requester.getId());
        if (optPerm.isEmpty()) {
            auditLogService.record(requester, AuditAction.UNAUTHORIZED_ACCESS, "DOCUMENT", documentUuid,
                    AuditResult.DENIED, "Unauthorized attempt to access unshared document.", request);
            throw new AccessDeniedVaultException("You do not have permission to access this document.");
        }

        DocumentPermission perm = optPerm.get();
        if (perm.isRevoked()) {
            auditLogService.record(requester, AuditAction.UNAUTHORIZED_ACCESS, "DOCUMENT", documentUuid,
                    AuditResult.DENIED, "Access denied: sharing permission has been revoked.", request);
            throw new AccessDeniedVaultException("Your access to this document has been revoked.");
        }
        if (perm.isExpired()) {
            auditLogService.record(requester, AuditAction.UNAUTHORIZED_ACCESS, "DOCUMENT", documentUuid,
                    AuditResult.DENIED, "Access denied: sharing permission has expired.", request);
            throw new AccessDeniedVaultException("Your access to this document has expired.");
        }
        if (required == PermissionType.DOWNLOAD && perm.getPermissionType() == PermissionType.VIEW) {
            auditLogService.record(requester, AuditAction.UNAUTHORIZED_ACCESS, "DOCUMENT", documentUuid,
                    AuditResult.DENIED, "Access denied: view-only user attempted to download document.", request);
            throw new AccessDeniedVaultException("Your permission is view-only. Downloading is not allowed.");
        }
        return doc;
    }

    private String resolveSharedPermission(User requester, Document doc) {
        return permissionRepository.findByDocumentIdAndSharedWithId(doc.getId(), requester.getId())
                .filter(DocumentPermission::isActive)
                .map(p -> p.getPermissionType().name())
                .orElse("NONE");
    }

    private byte[] decryptVersionSafely(User requester, Document doc, DocumentVersion version, HttpServletRequest request) {
        try {
            byte[] ciphertext = storageService.readEncryptedBytes(version.getStoragePath());
            return encryptionService.decrypt(
                    ciphertext,
                    version.getFileIvBase64(),
                    version.getWrappedDekBase64(),
                    version.getDekIvBase64(),
                    version.getMasterKeyVersion(),
                    version.getSha256Checksum(),
                    doc.getDocumentUuid(),
                    version.getVersionUuid(),
                    version.getVersionNumber()
            );
        } catch (IntegrityVerificationException ex) {
            auditLogService.record(requester, AuditAction.INTEGRITY_FAILURE, "DOCUMENT_VERSION", version.getVersionUuid(),
                    AuditResult.FAILURE,
                    "Cryptographic integrity verification failed for '" + doc.getTitle()
                            + "' v" + version.getVersionNumber() + ": possible tampering or corruption.",
                    request);
            throw new IntegrityVerificationException(
                    "Document integrity check failed. The encrypted file appears corrupted or tampered with.");
        }
    }

    private DocumentVersion buildVersionEntity(Document doc,
                                               String versionUuid,
                                               int versionNumber,
                                               FileValidationUtil.ValidatedFile meta,
                                               long plaintextLength,
                                               EncryptedPayload encrypted,
                                               String storagePath,
                                               String description,
                                               Integer restoredFromVersion,
                                               User uploader) {
        DocumentVersion v = new DocumentVersion();
        v.setVersionUuid(versionUuid);
        v.setDocument(doc);
        v.setVersionNumber(versionNumber);
        v.setOriginalFilename(meta.safeFilename());
        v.setMimeType(meta.canonicalMimeType());
        v.setFileSizeBytes(plaintextLength);
        v.setEncryptedSizeBytes(encrypted.ciphertext().length);
        v.setStoragePath(storagePath);
        v.setSha256Checksum(encrypted.sha256Checksum());
        v.setEncryptionAlgorithm(encrypted.algorithm());
        v.setFileIvBase64(encrypted.fileIvBase64());
        v.setWrappedDekBase64(encrypted.wrappedDekBase64());
        v.setDekIvBase64(encrypted.dekIvBase64());
        v.setMasterKeyVersion(encrypted.masterKeyVersion());
        v.setChangeDescription(description);
        v.setRestoredFromVersion(restoredFromVersion);
        v.setUploadedBy(uploader);
        return v;
    }

    private byte[] readBytesSafely(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new SmartVaultException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_READ_ERROR",
                    "Unable to read uploaded file content.", ex);
        }
    }

    private void registerRollbackFileCleanup(String relativePath) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        storageService.deleteQuietly(relativePath);
                    }
                }
            });
        }
    }

    private void scheduleFileDeletionsAfterCommit(List<String> paths) {
        if (paths.isEmpty()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    for (String p : paths) {
                        storageService.deleteQuietly(p);
                    }
                }
            });
        } else {
            for (String p : paths) {
                storageService.deleteQuietly(p);
            }
        }
    }

    private String stripExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        return idx > 0 ? filename.substring(0, idx) : filename;
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        return (idx > 0 && idx < filename.length() - 1) ? filename.substring(idx + 1).toLowerCase() : "txt";
    }
}
