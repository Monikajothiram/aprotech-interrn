package com.smartvault.controller.api;

import com.smartvault.dto.ShareDocumentRequest;
import com.smartvault.dto.SharePermissionDto;
import com.smartvault.dto.UpdatePermissionRequest;
import com.smartvault.entity.User;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.SharingService;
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
@RequestMapping("/api/shares")
@Tag(name = "Sharing & Permissions", description = "Document sharing, view/download permissions, expiration, and revocation")
public class ShareApiController {

    private final SharingService sharingService;
    private final UserService userService;

    public ShareApiController(SharingService sharingService, UserService userService) {
        this.sharingService = sharingService;
        this.userService = userService;
    }

    @GetMapping("/with-me")
    @Operation(summary = "List active documents shared with the current user")
    public List<SharePermissionDto> sharedWithMe(@AuthenticationPrincipal SmartVaultUserDetails principal) {
        return sharingService.listSharedWithMe(principal.getId());
    }

    @GetMapping("/by-me")
    @Operation(summary = "List documents shared by the current user")
    public List<SharePermissionDto> sharedByMe(@AuthenticationPrincipal SmartVaultUserDetails principal) {
        return sharingService.listSharedByMe(principal.getId());
    }

    @GetMapping("/document/{documentUuid}")
    @Operation(summary = "List permissions for a document owned by the current user")
    public List<SharePermissionDto> listForDocument(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                    @PathVariable String documentUuid) {
        User owner = userService.requireUserById(principal.getId());
        return sharingService.listDocumentPermissions(owner, documentUuid);
    }

    @PostMapping("/document/{documentUuid}")
    @Operation(summary = "Share an owned document with another registered user")
    public ResponseEntity<SharePermissionDto> share(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                    @PathVariable String documentUuid,
                                                    @Valid @RequestBody ShareDocumentRequest request,
                                                    HttpServletRequest httpRequest) {
        User owner = userService.requireUserById(principal.getId());
        SharePermissionDto dto = sharingService.shareDocument(owner, documentUuid, request, httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @PutMapping("/{permissionUuid}")
    @Operation(summary = "Update permission level or expiration date for an existing share")
    public SharePermissionDto update(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                     @PathVariable String permissionUuid,
                                     @Valid @RequestBody UpdatePermissionRequest request,
                                     HttpServletRequest httpRequest) {
        User owner = userService.requireUserById(principal.getId());
        return sharingService.updatePermission(owner, permissionUuid, request, httpRequest);
    }

    @DeleteMapping("/{permissionUuid}")
    @Operation(summary = "Revoke sharing access")
    public ResponseEntity<Map<String, String>> revoke(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                      @PathVariable String permissionUuid,
                                                      HttpServletRequest httpRequest) {
        User owner = userService.requireUserById(principal.getId());
        sharingService.revokePermission(owner, permissionUuid, httpRequest);
        return ResponseEntity.ok(Map.of("message", "Access revoked."));
    }
}
