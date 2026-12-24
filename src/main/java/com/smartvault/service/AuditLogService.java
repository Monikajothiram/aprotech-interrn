package com.smartvault.service;

import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditLog;
import com.smartvault.entity.AuditResult;
import com.smartvault.entity.User;
import com.smartvault.repository.AuditLogRepository;
import com.smartvault.util.RequestMetadataUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Append-only audit logging service.
 * Persists events in REQUIRES_NEW transactions so denied or rolled-back security events
 * are still recorded durably.
 */
@Service
public class AuditLogService {

    private static final Logger log = LoggerFactory.getLogger(AuditLogService.class);

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(User user,
                       AuditAction action,
                       String resourceType,
                       String resourceId,
                       AuditResult result,
                       String description,
                       HttpServletRequest request) {
        record(
                user != null ? user.getId() : null,
                user != null ? user.getEmail() : null,
                action,
                resourceType,
                resourceId,
                result,
                description,
                request != null ? RequestMetadataUtil.extractIp(request) : "system",
                request != null ? RequestMetadataUtil.extractUserAgent(request) : "system"
        );
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Long userId,
                       String userEmail,
                       AuditAction action,
                       String resourceType,
                       String resourceId,
                       AuditResult result,
                       String description,
                       String ipAddress,
                       String userAgent) {
        try {
            AuditLog entry = new AuditLog();
            entry.setUserId(userId);
            entry.setUserEmail(userEmail != null ? RequestMetadataUtil.sanitize(userEmail, 190) : null);
            entry.setAction(action);
            entry.setResourceType(resourceType != null ? RequestMetadataUtil.sanitize(resourceType, 40) : null);
            entry.setResourceId(resourceId != null ? RequestMetadataUtil.sanitize(resourceId, 100) : null);
            entry.setResult(result);
            entry.setDescription(RequestMetadataUtil.sanitize(description, 1000));
            entry.setIpAddress(RequestMetadataUtil.sanitize(ipAddress, 64));
            entry.setUserAgent(RequestMetadataUtil.sanitize(userAgent, 255));
            auditLogRepository.save(entry);
        } catch (Exception ex) {
            log.error("Failed to persist audit event {}: {}", action, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> getUserLogs(Long userId, Pageable pageable) {
        return auditLogRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> getRecentUserLogs(Long userId) {
        return auditLogRepository.findTop15ByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> searchSystemLogs(AuditAction action,
                                           AuditResult result,
                                           String query,
                                           Instant fromDate,
                                           Instant toDate,
                                           Pageable pageable) {
        return auditLogRepository.searchSystemLogs(action, result, query, fromDate, toDate, pageable);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> getRecentSystemLogs() {
        return auditLogRepository.findTop15ByOrderByCreatedAtDesc();
    }
}
