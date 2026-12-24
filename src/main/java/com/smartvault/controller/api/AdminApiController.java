package com.smartvault.controller.api;

import com.smartvault.dto.*;
import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.User;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.AdminService;
import com.smartvault.service.AnalyticsService;
import com.smartvault.service.AuditLogService;
import com.smartvault.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administration", description = "Admin-only user, quota, metadata, analytics, and audit management")
public class AdminApiController {

    private final AdminService adminService;
    private final AnalyticsService analyticsService;
    private final AuditLogService auditLogService;
    private final UserService userService;

    public AdminApiController(AdminService adminService,
                              AnalyticsService analyticsService,
                              AuditLogService auditLogService,
                              UserService userService) {
        this.adminService = adminService;
        this.analyticsService = analyticsService;
        this.auditLogService = auditLogService;
        this.userService = userService;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Get system-wide admin dashboard analytics")
    public AdminDashboardDto dashboard() {
        return analyticsService.buildAdminDashboard();
    }

    @GetMapping("/users")
    @Operation(summary = "Search and filter registered users")
    public PagedResponse<UserDto> listUsers(
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "active", required = false) Boolean active,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        Page<UserDto> result = adminService.listUsers(query, active,
                PageRequest.of(Math.max(0, page), Math.min(100, size), Sort.by("createdAt").descending()));
        return DtoMapper.toPagedResponse(result, result.getContent());
    }

    @PutMapping("/users/{userUuid}/status")
    @Operation(summary = "Activate or deactivate a user account")
    public UserDto setStatus(@AuthenticationPrincipal SmartVaultUserDetails principal,
                             @PathVariable String userUuid,
                             @RequestBody Map<String, Boolean> body,
                             HttpServletRequest request) {
        User admin = userService.requireUserById(principal.getId());
        boolean active = Boolean.TRUE.equals(body.get("active"));
        return adminService.setUserActiveStatus(admin, userUuid, active, request);
    }

    @PutMapping("/users/{userUuid}/quota")
    @Operation(summary = "Update a user's assigned storage quota")
    public UserDto updateQuota(@AuthenticationPrincipal SmartVaultUserDetails principal,
                               @PathVariable String userUuid,
                               @Valid @RequestBody AdminQuotaUpdateRequest body,
                               HttpServletRequest request) {
        User admin = userService.requireUserById(principal.getId());
        return adminService.updateUserQuota(admin, userUuid, body.getQuotaBytes(), request);
    }

    @GetMapping("/documents/metadata")
    @Operation(summary = "View document metadata only (no private content or encryption keys)")
    public PagedResponse<DocumentDto> documentMetadata(
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "25") int size) {
        Page<DocumentDto> result = adminService.listDocumentMetadata(query,
                PageRequest.of(Math.max(0, page), Math.min(100, size), Sort.by("createdAt").descending()));
        return DtoMapper.toPagedResponse(result, result.getContent());
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "Search system-wide append-only audit logs")
    public PagedResponse<AuditLogDto> auditLogs(
            @RequestParam(value = "action", required = false) AuditAction action,
            @RequestParam(value = "result", required = false) AuditResult result,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "fromDate", required = false) String fromDate,
            @RequestParam(value = "toDate", required = false) String toDate,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "30") int size) {
        Instant from = parseDate(fromDate, false);
        Instant to = parseDate(toDate, true);
        Page<AuditLogDto> pageRes = auditLogService
                .searchSystemLogs(action, result, query, from, to, PageRequest.of(Math.max(0, page), Math.min(100, size)))
                .map(DtoMapper::toAuditLogDto);
        return DtoMapper.toPagedResponse(pageRes, pageRes.getContent());
    }

    private Instant parseDate(String dateStr, boolean endOfDay) {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        try {
            LocalDate d = LocalDate.parse(dateStr.trim());
            return endOfDay ? d.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().minusMillis(1)
                            : d.atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (Exception ex) {
            return null;
        }
    }
}
