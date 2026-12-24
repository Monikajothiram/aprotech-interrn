package com.smartvault.controller.api;

import com.smartvault.dto.*;
import com.smartvault.entity.DocumentCategory;
import com.smartvault.entity.User;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.DocumentService;
import com.smartvault.service.DocumentService.DecryptedDocumentContent;
import com.smartvault.service.UserService;
import com.smartvault.util.RequestMetadataUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/documents")
@Tag(name = "Documents", description = "Encrypted upload, download, preview, organization, search, and version history")
public class DocumentApiController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("title", "createdAt", "updatedAt", "currentSizeBytes", "lastAccessedAt");

    private final DocumentService documentService;
    private final UserService userService;

    public DocumentApiController(DocumentService documentService, UserService userService) {
        this.documentService = documentService;
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "Search, filter, sort, and paginate user's own documents")
    public PagedResponse<DocumentDto> list(
            @AuthenticationPrincipal SmartVaultUserDetails principal,
            @RequestParam(value = "folderUuid", required = false) String folderUuid,
            @RequestParam(value = "rootOnly", defaultValue = "false") boolean rootOnly,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "category", required = false) DocumentCategory category,
            @RequestParam(value = "favorite", defaultValue = "false") boolean favorite,
            @RequestParam(value = "fromDate", required = false) String fromDate,
            @RequestParam(value = "toDate", required = false) String toDate,
            @RequestParam(value = "sortBy", defaultValue = "createdAt") String sortBy,
            @RequestParam(value = "sortDir", defaultValue = "desc") String sortDir,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        String safeSort = ALLOWED_SORT_FIELDS.contains(sortBy) ? sortBy : "createdAt";
        Sort sort = "asc".equalsIgnoreCase(sortDir) ? Sort.by(safeSort).ascending() : Sort.by(safeSort).descending();
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size)), sort);

        boolean hasFolderFilter = rootOnly || (folderUuid != null && !folderUuid.isBlank());
        String targetFolder = rootOnly ? null : folderUuid;
        Instant from = parseStartOfDay(fromDate);
        Instant to = parseEndOfDay(toDate);

        Page<DocumentDto> result = documentService.searchOwnedDocuments(
                principal.getId(), hasFolderFilter, targetFolder, query, category, favorite, from, to, pageable);
        return DtoMapper.toPagedResponse(result, result.getContent());
    }

    @GetMapping("/recent")
    @Operation(summary = "Get recently uploaded and recently accessed documents")
    public List<DocumentDto> recent(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                    @RequestParam(value = "type", defaultValue = "uploaded") String type) {
        if ("accessed".equalsIgnoreCase(type)) {
            return documentService.getRecentlyAccessedDocuments(principal.getId());
        }
        return documentService.getRecentDocuments(principal.getId());
    }

    @GetMapping("/{documentUuid}")
    @Operation(summary = "Get document metadata (owner or active shared recipient)")
    public DocumentDto details(@AuthenticationPrincipal SmartVaultUserDetails principal,
                               @PathVariable String documentUuid,
                               HttpServletRequest request) {
        User user = userService.requireUserById(principal.getId());
        return documentService.getDocumentMetadata(user, documentUuid, request);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload and AES-256-GCM encrypt a document")
    public ResponseEntity<DocumentDto> upload(
            @AuthenticationPrincipal SmartVaultUserDetails principal,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "folderUuid", required = false) String folderUuid,
            @RequestParam(value = "title", required = false) String title,
            HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        DocumentDto created = documentService.uploadDocument(owner, file, folderUuid, title, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{documentUuid}/download")
    @Operation(summary = "Authorize, verify integrity, decrypt, and download current document version")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                           @PathVariable String documentUuid,
                                           HttpServletRequest request) {
        User user = userService.requireUserById(principal.getId());
        DecryptedDocumentContent content = documentService.downloadCurrentDocument(user, documentUuid, request);
        return buildFileResponse(content, false);
    }

    @GetMapping("/{documentUuid}/preview")
    @Operation(summary = "Safe inline preview for PDF, images, and plain text/CSV")
    public ResponseEntity<byte[]> preview(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                          @PathVariable String documentUuid,
                                          HttpServletRequest request) {
        User user = userService.requireUserById(principal.getId());
        DecryptedDocumentContent content = documentService.previewDocument(user, documentUuid, request);
        return buildFileResponse(content, true);
    }

    @PutMapping("/{documentUuid}/rename")
    @Operation(summary = "Rename a document")
    public DocumentDto rename(@AuthenticationPrincipal SmartVaultUserDetails principal,
                              @PathVariable String documentUuid,
                              @Valid @RequestBody DocumentRenameRequest body,
                              HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        return documentService.renameDocument(owner, documentUuid, body.getTitle(), request);
    }

    @PutMapping("/{documentUuid}/move")
    @Operation(summary = "Move a document to another folder or root")
    public DocumentDto move(@AuthenticationPrincipal SmartVaultUserDetails principal,
                            @PathVariable String documentUuid,
                            @RequestBody DocumentMoveRequest body,
                            HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        return documentService.moveDocument(owner, documentUuid, body.getTargetFolderUuid(), request);
    }

    @PutMapping("/{documentUuid}/favorite")
    @Operation(summary = "Toggle favorite flag on a document")
    public DocumentDto toggleFavorite(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                      @PathVariable String documentUuid,
                                      HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        return documentService.toggleFavorite(owner, documentUuid, request);
    }

    @DeleteMapping("/{documentUuid}")
    @Operation(summary = "Soft-delete a document (move to Recycle Bin)")
    public ResponseEntity<Map<String, String>> softDelete(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                          @PathVariable String documentUuid,
                                                          HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        documentService.softDeleteDocument(owner, documentUuid, request);
        return ResponseEntity.ok(Map.of("message", "Document moved to Recycle Bin."));
    }

    // ---- Version Management ----

    @GetMapping("/{documentUuid}/versions")
    @Operation(summary = "List version history for a document")
    public List<DocumentVersionDto> versions(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                             @PathVariable String documentUuid,
                                             HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        return documentService.getVersionHistory(owner, documentUuid, request);
    }

    @PostMapping(value = "/{documentUuid}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a new encrypted version of an existing document")
    public ResponseEntity<DocumentVersionDto> uploadVersion(
            @AuthenticationPrincipal SmartVaultUserDetails principal,
            @PathVariable String documentUuid,
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "changeDescription", required = false) String changeDescription,
            HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        DocumentVersionDto created = documentService.uploadNewVersion(owner, documentUuid, file, changeDescription, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{documentUuid}/versions/{versionNumber}/download")
    @Operation(summary = "Download a specific previous version of a document")
    public ResponseEntity<byte[]> downloadVersion(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                  @PathVariable String documentUuid,
                                                  @PathVariable int versionNumber,
                                                  HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        DecryptedDocumentContent content = documentService.downloadVersion(owner, documentUuid, versionNumber, request);
        return buildFileResponse(content, false);
    }

    @PostMapping("/{documentUuid}/versions/{versionNumber}/restore")
    @Operation(summary = "Restore a previous version as a new current version (preserving history)")
    public ResponseEntity<DocumentVersionDto> restoreVersion(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                             @PathVariable String documentUuid,
                                                             @PathVariable int versionNumber,
                                                             HttpServletRequest request) {
        User owner = userService.requireUserById(principal.getId());
        DocumentVersionDto restored = documentService.restoreVersion(owner, documentUuid, versionNumber, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(restored);
    }

    private ResponseEntity<byte[]> buildFileResponse(DecryptedDocumentContent content, boolean inline) {
        String safeName = RequestMetadataUtil.sanitizeHeaderFilename(content.filename());
        ContentDisposition disposition = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(safeName, StandardCharsets.UTF_8)
                .build();

        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            if (inline) {
                if ("txt".equalsIgnoreCase(content.extension()) || "csv".equalsIgnoreCase(content.extension())) {
                    mediaType = new MediaType("text", "plain", StandardCharsets.UTF_8);
                } else {
                    mediaType = MediaType.parseMediaType(content.mimeType());
                }
            }
        } catch (Exception ignored) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        headers.setContentDisposition(disposition);
        headers.setCacheControl(CacheControl.noStore().mustRevalidate().cachePrivate());
        headers.setPragma("no-cache");
        headers.add("X-Content-Type-Options", "nosniff");
        headers.add("X-SmartVault-Integrity-SHA256", content.sha256Checksum());
        headers.add("X-SmartVault-Version", String.valueOf(content.versionNumber()));

        return ResponseEntity.ok()
                .headers(headers)
                .contentLength(content.data().length)
                .body(content.data());
    }

    private Instant parseStartOfDay(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(dateStr.trim()).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (Exception ex) {
            return null;
        }
    }

    private Instant parseEndOfDay(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(dateStr.trim()).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusMillis(1);
        } catch (Exception ex) {
            return null;
        }
    }
}
