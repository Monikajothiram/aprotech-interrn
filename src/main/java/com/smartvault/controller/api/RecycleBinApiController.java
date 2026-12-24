package com.smartvault.controller.api;

import com.smartvault.dto.DocumentDto;
import com.smartvault.dto.FolderDto;
import com.smartvault.entity.User;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.DocumentService;
import com.smartvault.service.FolderService;
import com.smartvault.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/recycle-bin")
@Tag(name = "Recycle Bin", description = "Soft-deleted documents and folders restoration and permanent deletion")
public class RecycleBinApiController {

    private final DocumentService documentService;
    private final FolderService folderService;
    private final UserService userService;

    public RecycleBinApiController(DocumentService documentService,
                                   FolderService folderService,
                                   UserService userService) {
        this.documentService = documentService;
        this.folderService = folderService;
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "List soft-deleted documents and folders")
    public Map<String, Object> list(@AuthenticationPrincipal SmartVaultUserDetails principal) {
        List<DocumentDto> docs = documentService.listRecycleBinDocuments(principal.getId());
        List<FolderDto> folders = folderService.listDeletedFolders(principal.getId());
        return Map.of("documents", docs, "folders", folders);
    }

    @PostMapping("/documents/{documentUuid}/restore")
    @Operation(summary = "Restore a soft-deleted document")
    public DocumentDto restoreDocument(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                       @PathVariable String documentUuid,
                                       HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        return documentService.restoreDocument(owner, documentUuid, request);
    }

    @DeleteMapping("/documents/{documentUuid}")
    @Operation(summary = "Permanently delete a document and all encrypted versions")
    public ResponseEntity<Map<String, String>> permanentDeleteDocument(
            @AuthenticationPrincipal SmartVaultUserDetails principal,
            @PathVariable String documentUuid,
            HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        documentService.permanentDeleteDocument(owner, documentUuid, request);
        return ResponseEntity.ok(Map.of("message", "Document permanently deleted."));
    }

    @PostMapping("/folders/{folderUuid}/restore")
    @Operation(summary = "Restore a soft-deleted folder")
    public ResponseEntity<Map<String, String>> restoreFolder(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                             @PathVariable String folderUuid,
                                                             HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        folderService.restoreFolder(owner, folderUuid, request);
        return ResponseEntity.ok(Map.of("message", "Folder restored."));
    }

    @DeleteMapping("/folders/{folderUuid}")
    @Operation(summary = "Permanently delete a soft-deleted folder and its contents")
    public ResponseEntity<Map<String, String>> permanentDeleteFolder(
            @AuthenticationPrincipal SmartVaultUserDetails principal,
            @PathVariable String folderUuid,
            HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        folderService.permanentDeleteFolder(owner, folderUuid, request);
        return ResponseEntity.ok(Map.of("message", "Folder permanently deleted."));
    }

    @DeleteMapping("/empty")
    @Operation(summary = "Permanently delete all soft-deleted documents in Recycle Bin")
    public ResponseEntity<Map<String, Object>> empty(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                     HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        int count = documentService.emptyRecycleBin(owner, request);
        return ResponseEntity.ok(Map.of("message", "Recycle Bin emptied.", "deletedDocuments", count));
    }
}
