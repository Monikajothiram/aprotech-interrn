package com.smartvault.controller.api;

import com.smartvault.dto.FolderDto;
import com.smartvault.dto.FolderRequest;
import com.smartvault.entity.User;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.FolderService;
import com.smartvault.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/folders")
@Tag(name = "Folders", description = "Folder hierarchy management with circular reference protection")
public class FolderApiController {

    private final FolderService folderService;
    private final UserService userService;

    public FolderApiController(FolderService folderService, UserService userService) {
        this.folderService = folderService;
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "List folders under optional parent folder UUID")
    public List<FolderDto> list(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                @RequestParam(value = "parentUuid", required = false) String parentUuid,
                                @RequestParam(value = "all", defaultValue = "false") boolean all) {
        if (all) {
            return folderService.listAllActiveFolders(principal.getId());
        }
        return folderService.listFolders(principal.getId(), parentUuid);
    }

    @GetMapping("/{folderUuid}/breadcrumb")
    @Operation(summary = "Get ancestor breadcrumb trail for a folder")
    public List<FolderDto> breadcrumb(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                      @PathVariable String folderUuid) {
        return folderService.getBreadcrumb(principal.getId(), folderUuid);
    }

    @PostMapping
    @Operation(summary = "Create a new folder")
    public ResponseEntity<FolderDto> create(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                            @Valid @RequestBody FolderRequest request,
                                            HttpServletRequest httpRequest) {
        User owner = userService.requireUserById(principal.getId());
        FolderDto created = folderService.createFolder(owner, request.getName(), request.getParentUuid(), httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{folderUuid}")
    @Operation(summary = "Rename a folder")
    public FolderDto rename(@AuthenticationPrincipal SmartVaultUserDetails principal,
                            @PathVariable String folderUuid,
                            @Valid @RequestBody FolderRequest request,
                            HttpServletRequest httpRequest) {
        User owner = userService.requireUserById(principal.getId());
        return folderService.renameFolder(owner, folderUuid, request.getName(), httpRequest);
    }

    @PutMapping("/{folderUuid}/move")
    @Operation(summary = "Move a folder under a new parent (blocks circular hierarchies)")
    public FolderDto move(@AuthenticationPrincipal SmartVaultUserDetails principal,
                          @PathVariable String folderUuid,
                          @RequestBody Map<String, String> payload,
                          HttpServletRequest httpRequest) {
        User owner = userService.requireUserById(principal.getId());
        return folderService.moveFolder(owner, folderUuid, payload.get("targetParentUuid"), httpRequest);
    }

    @DeleteMapping("/{folderUuid}")
    @Operation(summary = "Soft-delete a folder and move contents to Recycle Bin")
    public ResponseEntity<Map<String, String>> softDelete(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                          @PathVariable String folderUuid,
                                                          HttpServletRequest httpRequest) {
        User owner = userService.requireUserById(principal.getId());
        folderService.softDeleteFolder(owner, folderUuid, httpRequest);
        return ResponseEntity.ok(Map.of("message", "Folder moved to Recycle Bin."));
    }
}
