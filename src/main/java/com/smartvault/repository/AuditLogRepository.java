package com.smartvault.repository;

import com.smartvault.entity.AuditAction;
import com.smartvault.entity.AuditLog;
import com.smartvault.entity.AuditResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    Page<AuditLog> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
    List<AuditLog> findTop15ByUserIdOrderByCreatedAtDesc(Long userId);
    List<AuditLog> findByUserIdAndActionOrderByCreatedAtDesc(Long userId, AuditAction action, Pageable pageable);

    @Query("""
        SELECT a FROM AuditLog a
        WHERE (:action IS NULL OR a.action = :action)
          AND (:result IS NULL OR a.result = :result)
          AND (:query IS NULL OR :query = ''
               OR LOWER(COALESCE(a.userEmail, '')) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(a.description) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(COALESCE(a.resourceId, '')) LIKE LOWER(CONCAT('%', :query, '%')))
          AND (:fromDate IS NULL OR a.createdAt >= :fromDate)
          AND (:toDate IS NULL OR a.createdAt <= :toDate)
        ORDER BY a.createdAt DESC
        """)
    Page<AuditLog> searchSystemLogs(@Param("action") AuditAction action,
                                    @Param("result") AuditResult result,
                                    @Param("query") String query,
                                    @Param("fromDate") Instant fromDate,
                                    @Param("toDate") Instant toDate,
                                    Pageable pageable);

    long countByUserIdAndAction(Long userId, AuditAction action);
    long countByActionAndCreatedAtAfter(AuditAction action, Instant since);
    long countByResultAndCreatedAtAfter(AuditResult result, Instant since);
    List<AuditLog> findTop15ByOrderByCreatedAtDesc();

    @Query("SELECT a FROM AuditLog a WHERE a.action IN :actions ORDER BY a.createdAt DESC")
    List<AuditLog> findRecentSecurityEvents(@Param("actions") List<AuditAction> actions, Pageable pageable);

    @Query("SELECT a.createdAt FROM AuditLog a WHERE a.action = :action AND a.createdAt >= :since")
    List<Instant> findActionTimestampsSince(@Param("action") AuditAction action, @Param("since") Instant since);

    @Query("SELECT a FROM AuditLog a WHERE a.userId = :userId ORDER BY a.createdAt DESC")
    List<AuditLog> findRecentForUserReport(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT a FROM AuditLog a ORDER BY a.createdAt DESC")
    List<AuditLog> findRecentForAdminReport(Pageable pageable);
}
