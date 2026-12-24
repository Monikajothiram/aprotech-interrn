package com.smartvault.service;

import com.smartvault.dto.FolderDto;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.Document;
import com.smartvault.entity.DocumentVersion;
import com.smartvault.entity.Folder;
import com.smartvault.entity.User;
import com.smartvault.exception.BadRequestException;
import com.smartvault.exception.ConflictException;
import com.smartvault.exception.ResourceNotFoundException;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.repository.DocumentPermissionRepository;
import com.smartvault.repository.DocumentRepository;
import com.smartvault.repository.DocumentVersionRepository;
import com.smartvault.repository.FolderRepository;
import com.smartvault.storage.FileStorageService;
import com.smartvault.util.FileValidationUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class FolderService {

    private final FolderRepository folderRepository;
    private final DocumentRepository documentRepository;
    private final DocumentVersionRepository versionRepository;
    private final DocumentPermissionRepository permissionRepository;
    private final StorageQuotaService quotaService;
    private final FileStorageService storageService;
    private final AuditLogService auditLogService;

    public FolderService(FolderRepository folderRepository,
                         DocumentRepository documentRepository,
                         DocumentVersionRepository versionRepository,
                         DocumentPermissionRepository permissionRepository,
                         StorageQuotaService quotaService,
                         FileStorageService storageService,
                         AuditLogService auditLogService) {
        this.folderRepository = folderRepository;
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.permissionRepository = permissionRepository;
        this.quotaService = quotaService;
        this.storageService = storageService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public FolderDto createFolder(User owner, String rawName, String parentUuid, HttpServletRequest request) {
        String name = FileValidationUtil.sanitizeFolderName(rawName);
        Folder parent = null;
        if (parentUuid != null && !parentUuid.isBlank()) {
            parent = folderRepository.findByFolderUuidAndOwnerId(parentUuid, owner.getId())
                    .filter(f -> !f.isDeleted())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent folder not found."));
            if (folderRepository.existsByOwnerIdAndParentIdAndNameIgnoreCaseAndDeletedFalse(owner.getId(), parent.getId(), name)) {
                throw new ConflictException("FOLDER_EXISTS", "A folder named '" + name + "' already exists in this location.");
            }
        } else {
            if (folderRepository.existsByOwnerIdAndParentIsNullAndNameIgnoreCaseAndDeletedFalse(owner.getId(), name)) {
                throw new ConflictException("FOLDER_EXISTS", "A folder named '" + name + "' already exists at root level.");
            }
        }

        Folder folder = new Folder();
        folder.setName(name);
        folder.setOwner(owner);
        folder.setParent(parent);
        folder = folderRepository.save(folder);

        auditLogService.record(owner, AuditAction.FOLDER_CREATED, "FOLDER", folder.getFolderUuid(),
                AuditResult.SUCCESS, "Created folder '" + name + "'.", request);
        return DtoMapper.toFolderDto(folder);
    }

    @Transactional
    public FolderDto renameFolder(User owner, String folderUuid, String rawName, HttpServletRequest request) {
        Folder folder = requireOwnedActiveFolder(owner.getId(), folderUuid);
        String newName = FileValidationUtil.sanitizeFolderName(rawName);
        if (!folder.getName().equalsIgnoreCase(newName)) {
            boolean duplicate = folder.getParent() == null
                    ? folderRepository.existsByOwnerIdAndParentIsNullAndNameIgnoreCaseAndDeletedFalse(owner.getId(), newName)
                    : folderRepository.existsByOwnerIdAndParentIdAndNameIgnoreCaseAndDeletedFalse(owner.getId(), folder.getParent().getId(), newName);
            if (duplicate) {
                throw new ConflictException("FOLDER_EXISTS", "Another folder named '" + newName + "' already exists here.");
            }
        }
        String oldName = folder.getName();
        folder.setName(newName);
        folder = folderRepository.save(folder);

        auditLogService.record(owner, AuditAction.FOLDER_RENAMED, "FOLDER", folder.getFolderUuid(),
                AuditResult.SUCCESS, "Renamed folder from '" + oldName + "' to '" + newName + "'.", request);
        return DtoMapper.toFolderDto(folder);
    }

    /**
     * Moves a folder under a new parent while strictly preventing circular folder hierarchies.
     */
    @Transactional
    public FolderDto moveFolder(User owner, String folderUuid, String targetParentUuid, HttpServletRequest request) {
        Folder folder = requireOwnedActiveFolder(owner.getId(), folderUuid);
        Folder newParent = null;
        if (targetParentUuid != null && !targetParentUuid.isBlank()) {
            newParent = requireOwnedActiveFolder(owner.getId(), targetParentUuid);
            if (newParent.getId().equals(folder.getId())) {
                throw new BadRequestException("CIRCULAR_FOLDER", "A folder cannot be moved into itself.");
            }
            // Walk up ancestors to prevent moving folder into its own descendant
            Folder cursor = newParent;
            Set<Long> visited = new HashSet<>();
            while (cursor != null) {
                if (cursor.getId().equals(folder.getId())) {
                    throw new BadRequestException("CIRCULAR_FOLDER", "Cannot move a folder into one of its own subfolders.");
                }
                if (!visited.add(cursor.getId())) {
                    throw new BadRequestException("CIRCULAR_FOLDER", "Invalid folder hierarchy detected.");
                }
                cursor = cursor.getParent();
            }
        }
        folder.setParent(newParent);
        folder = folderRepository.save(folder);

        auditLogService.record(owner, AuditAction.FOLDER_MOVED, "FOLDER", folder.getFolderUuid(),
                AuditResult.SUCCESS,
                "Moved folder '" + folder.getName() + "' to " + (newParent != null ? "'" + newParent.getName() + "'" : "root") + ".",
                request);
        return DtoMapper.toFolderDto(folder);
    }

    @Transactional(readOnly = true)
    public List<FolderDto> listFolders(Long ownerId, String parentUuid) {
        List<Folder> folders;
        if (parentUuid == null || parentUuid.isBlank()) {
            folders = folderRepository.findByOwnerIdAndParentIsNullAndDeletedFalseOrderByNameAsc(ownerId);
        } else {
            Folder parent = requireOwnedActiveFolder(ownerId, parentUuid);
            folders = folderRepository.findByOwnerIdAndParentIdAndDeletedFalseOrderByNameAsc(ownerId, parent.getId());
        }
        return folders.stream().map(DtoMapper::toFolderDto).toList();
    }

    @Transactional(readOnly = true)
    public List<FolderDto> listAllActiveFolders(Long ownerId) {
        return folderRepository.findByOwnerIdAndDeletedFalseOrderByNameAsc(ownerId).stream()
                .map(DtoMapper::toFolderDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FolderDto> listDeletedFolders(Long ownerId) {
        return folderRepository.findByOwnerIdAndDeletedTrueOrderByDeletedAtDesc(ownerId).stream()
                .map(DtoMapper::toFolderDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FolderDto> getBreadcrumb(Long ownerId, String folderUuid) {
        if (folderUuid == null || folderUuid.isBlank()) {
            return List.of();
        }
        Folder cursor = requireOwnedActiveFolder(ownerId, folderUuid);
        List<FolderDto> trail = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        while (cursor != null && visited.add(cursor.getId())) {
            trail.add(DtoMapper.toFolderDto(cursor));
            cursor = cursor.getParent();
        }
        Collections.reverse(trail);
        return trail;
    }

    @Transactional
    public void softDeleteFolder(User owner, String folderUuid, HttpServletRequest request) {
        Folder folder = requireOwnedActiveFolder(owner.getId(), folderUuid);
        Instant now = Instant.now();
        softDeleteRecursive(owner.getId(), folder, now);
        auditLogService.record(owner, AuditAction.FOLDER_SOFT_DELETED, "FOLDER", folder.getFolderUuid(),
                AuditResult.SUCCESS, "Moved folder '" + folder.getName() + "' and its contents to Recycle Bin.", request);
    }

    private void softDeleteRecursive(Long ownerId, Folder folder, Instant now) {
        folder.setDeleted(true);
        folder.setDeletedAt(now);
        folderRepository.save(folder);

        List<Document> docs = documentRepository.findByOwnerIdAndFolderIdAndDeletedFalse(ownerId, folder.getId());
        for (Document doc : docs) {
            doc.setDeleted(true);
            doc.setDeletedAt(now);
            documentRepository.save(doc);
        }

        List<Folder> children = folderRepository.findByOwnerIdAndParentIdAndDeletedFalseOrderByNameAsc(ownerId, folder.getId());
        for (Folder child : children) {
            softDeleteRecursive(ownerId, child, now);
        }
    }

    @Transactional
    public void restoreFolder(User owner, String folderUuid, HttpServletRequest request) {
        Folder folder = folderRepository.findByFolderUuidAndOwnerId(folderUuid, owner.getId())
                .filter(Folder::isDeleted)
                .orElseThrow(() -> new ResourceNotFoundException("Deleted folder not found."));

        // If parent is still deleted, restore to root level
        if (folder.getParent() != null && folder.getParent().isDeleted()) {
            folder.setParent(null);
        }
        folder.setDeleted(false);
        folder.setDeletedAt(null);
        folderRepository.save(folder);

        auditLogService.record(owner, AuditAction.FOLDER_RESTORED, "FOLDER", folder.getFolderUuid(),
                AuditResult.SUCCESS, "Restored folder '" + folder.getName() + "' from Recycle Bin.", request);
    }

    @Transactional
    public void permanentDeleteFolder(User owner, String folderUuid, HttpServletRequest request) {
        Folder folder = folderRepository.findByFolderUuidAndOwnerId(folderUuid, owner.getId())
                .filter(Folder::isDeleted)
                .orElseThrow(() -> new ResourceNotFoundException("Deleted folder not found."));

        List<String> filesToDelete = new ArrayList<>();
        long totalFreedBytes = collectAndDeleteSubtree(owner.getId(), folder, filesToDelete);

        if (totalFreedBytes > 0) {
            quotaService.release(owner, totalFreedBytes);
        }

        scheduleFileDeletionsAfterCommit(filesToDelete);

        auditLogService.record(owner, AuditAction.FOLDER_PERMANENT_DELETED, "FOLDER", folderUuid,
                AuditResult.SUCCESS, "Permanently deleted folder '" + folder.getName() + "' and its contents.", request);
    }

    private long collectAndDeleteSubtree(Long ownerId, Folder folder, List<String> filesToDelete) {
        long freed = 0L;
        List<Folder> children = folderRepository.findByParentIdAndOwnerId(folder.getId(), ownerId);
        for (Folder child : children) {
            freed += collectAndDeleteSubtree(ownerId, child, filesToDelete);
        }
        List<Document> docs = documentRepository.findByOwnerIdAndFolderIdAndDeletedFalse(ownerId, folder.getId());
        // Include deleted docs still referencing this folder
        List<Document> allDocsInFolder = new ArrayList<>(docs);
        for (Document deletedDoc : documentRepository.findByOwnerIdAndDeletedTrueOrderByDeletedAtDesc(ownerId)) {
            if (deletedDoc.getFolder() != null && deletedDoc.getFolder().getId().equals(folder.getId())) {
                allDocsInFolder.add(deletedDoc);
            }
        }
        Set<Long> seen = new HashSet<>();
        for (Document doc : allDocsInFolder) {
            if (!seen.add(doc.getId())) {
                continue;
            }
            List<DocumentVersion> versions = versionRepository.findByDocumentIdOrderByVersionNumberDesc(doc.getId());
            for (DocumentVersion v : versions) {
                filesToDelete.add(v.getStoragePath());
                freed += v.getFileSizeBytes();
            }
            permissionRepository.deleteByDocumentId(doc.getId());
            versionRepository.deleteAll(versions);
            documentRepository.delete(doc);
        }
        folderRepository.delete(folder);
        folderRepository.flush();
        return freed;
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

    @Transactional(readOnly = true)
    public Folder requireOwnedActiveFolder(Long ownerId, String folderUuid) {
        return folderRepository.findByFolderUuidAndOwnerId(folderUuid, ownerId)
                .filter(f -> !f.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found."));
    }
}
