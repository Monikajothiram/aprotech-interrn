package com.smartvault.controller.api;

import com.smartvault.entity.User;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.PdfReportService;
import com.smartvault.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/reports")
@Tag(name = "PDF Reports", description = "Downloadable SmartVault-branded PDF reports generated with Apache PDFBox")
public class ReportApiController {

    private final PdfReportService pdfReportService;
    private final UserService userService;

    public ReportApiController(PdfReportService pdfReportService, UserService userService) {
        this.pdfReportService = pdfReportService;
        this.userService = userService;
    }

    @GetMapping("/user/inventory")
    @Operation(summary = "Download personal Document Inventory PDF report")
    public ResponseEntity<byte[]> userInventory(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                HttpServletRequest request) {
        User user = userService.requireUserById(principal.getId());
        return pdfResponse(pdfReportService.generateUserDocumentInventory(user, request), "smartvault-document-inventory.pdf");
    }

    @GetMapping("/user/storage")
    @Operation(summary = "Download personal Storage Usage PDF report")
    public ResponseEntity<byte[]> userStorage(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                              HttpServletRequest request) {
        User user = userService.requireUserById(principal.getId());
        return pdfResponse(pdfReportService.generateUserStorageReport(user, request), "smartvault-storage-usage.pdf");
    }

    @GetMapping("/user/activity")
    @Operation(summary = "Download personal Document Activity History PDF report")
    public ResponseEntity<byte[]> userActivity(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                               HttpServletRequest request) {
        User user = userService.requireUserById(principal.getId());
        return pdfResponse(pdfReportService.generateUserActivityReport(user, request), "smartvault-activity-history.pdf");
    }

    @GetMapping("/admin/users")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Download Admin User Statistics PDF report")
    public ResponseEntity<byte[]> adminUsers(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                             HttpServletRequest request) {
        User admin = userService.requireUserById(principal.getId());
        return pdfResponse(pdfReportService.generateAdminUserStatsReport(admin, request), "smartvault-admin-users.pdf");
    }

    @GetMapping("/admin/storage")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Download Admin Storage Utilization PDF report")
    public ResponseEntity<byte[]> adminStorage(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                               HttpServletRequest request) {
        User admin = userService.requireUserById(principal.getId());
        return pdfResponse(pdfReportService.generateAdminStorageReport(admin, request), "smartvault-admin-storage.pdf");
    }

    @GetMapping("/admin/security")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Download Admin Security Activity PDF report")
    public ResponseEntity<byte[]> adminSecurity(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                HttpServletRequest request) {
        User admin = userService.requireUserById(principal.getId());
        return pdfResponse(pdfReportService.generateAdminSecurityReport(admin, request), "smartvault-admin-security.pdf");
    }

    @GetMapping("/admin/audit")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Download Admin System Audit Summary PDF report")
    public ResponseEntity<byte[]> adminAudit(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                             HttpServletRequest request) {
        User admin = userService.requireUserById(principal.getId());
        return pdfResponse(pdfReportService.generateAdminAuditSummaryReport(admin, request), "smartvault-admin-audit.pdf");
    }

    private ResponseEntity<byte[]> pdfResponse(byte[] bytes, String filename) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());
        headers.setCacheControl(CacheControl.noStore().cachePrivate());
        headers.add("X-Content-Type-Options", "nosniff");
        return ResponseEntity.ok().headers(headers).contentLength(bytes.length).body(bytes);
    }
}
