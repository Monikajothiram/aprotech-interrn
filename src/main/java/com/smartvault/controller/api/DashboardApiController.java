package com.smartvault.controller.api;

import com.smartvault.dto.AuditLogDto;
import com.smartvault.dto.NotificationDto;
import com.smartvault.dto.PagedResponse;
import com.smartvault.dto.UserDashboardDto;
import com.smartvault.entity.User;
import com.smartvault.mapper.DtoMapper;
import com.smartvault.security.SmartVaultUserDetails;
import com.smartvault.service.AnalyticsService;
import com.smartvault.service.AuditLogService;
import com.smartvault.service.NotificationService;
import com.smartvault.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
@Tag(name = "Dashboard, Notifications & Activity", description = "User analytics, notifications, and personal activity history")
public class DashboardApiController {

    private final AnalyticsService analyticsService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final UserService userService;

    public DashboardApiController(AnalyticsService analyticsService,
                                  NotificationService notificationService,
                                  AuditLogService auditLogService,
                                  UserService userService) {
        this.analyticsService = analyticsService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.userService = userService;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Get real database-driven user dashboard analytics")
    public UserDashboardDto dashboard(@AuthenticationPrincipal SmartVaultUserDetails principal) {
        User user = userService.requireUserById(principal.getId());
        return analyticsService.buildUserDashboard(user);
    }

    @GetMapping("/notifications")
    @Operation(summary = "List paginated notifications for the current user")
    public PagedResponse<NotificationDto> notifications(
            @AuthenticationPrincipal SmartVaultUserDetails principal,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {
        Page<NotificationDto> result = notificationService
                .getUserNotifications(principal.getId(), PageRequest.of(Math.max(0, page), Math.min(100, size)))
                .map(DtoMapper::toNotificationDto);
        return DtoMapper.toPagedResponse(result, result.getContent());
    }

    @GetMapping("/notifications/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal SmartVaultUserDetails principal) {
        return Map.of("count", notificationService.getUnreadCount(principal.getId()));
    }

    @PutMapping("/notifications/{notificationUuid}/read")
    public ResponseEntity<Map<String, String>> markRead(@AuthenticationPrincipal SmartVaultUserDetails principal,
                                                        @PathVariable String notificationUuid) {
        notificationService.markAsRead(notificationUuid, principal.getId());
        return ResponseEntity.ok(Map.of("message", "Marked as read."));
    }

    @PutMapping("/notifications/read-all")
    public Map<String, Object> markAllRead(@AuthenticationPrincipal SmartVaultUserDetails principal) {
        int updated = notificationService.markAllAsRead(principal.getId());
        return Map.of("message", "All notifications marked as read.", "updated", updated);
    }

    @GetMapping("/audit-logs/me")
    @Operation(summary = "List paginated personal activity logs")
    public PagedResponse<AuditLogDto> myActivity(
            @AuthenticationPrincipal SmartVaultUserDetails principal,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "25") int size) {
        Page<AuditLogDto> result = auditLogService
                .getUserLogs(principal.getId(), PageRequest.of(Math.max(0, page), Math.min(100, size)))
                .map(DtoMapper::toAuditLogDto);
        return DtoMapper.toPagedResponse(result, result.getContent());
    }
}
