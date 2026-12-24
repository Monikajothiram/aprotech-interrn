package com.smartvault.repository;

import com.smartvault.entity.DocumentPermission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DocumentPermissionRepository extends JpaRepository<DocumentPermission, Long> {
    Optional<DocumentPermission> findByPermissionUuid(String permissionUuid);
    Optional<DocumentPermission> findByDocumentIdAndSharedWithId(Long documentId, Long sharedWithId);

    @Query("""
        SELECT p FROM DocumentPermission p
        JOIN FETCH p.document d
        JOIN FETCH p.sharedBy sb
        JOIN FETCH p.sharedWith sw
        WHERE p.sharedWith.id = :userId
          AND p.revoked = false
          AND (p.expiresAt IS NULL OR p.expiresAt > :now)
          AND d.deleted = false
        ORDER BY p.updatedAt DESC
        """)
    List<DocumentPermission> findActiveSharedWithUser(@Param("userId") Long userId, @Param("now") Instant now);

    @Query("""
        SELECT p FROM DocumentPermission p
        JOIN FETCH p.document d
        JOIN FETCH p.sharedBy sb
        JOIN FETCH p.sharedWith sw
        WHERE p.sharedBy.id = :userId
          AND d.deleted = false
        ORDER BY p.updatedAt DESC
        """)
    List<DocumentPermission> findSharedByUser(@Param("userId") Long userId);

    @Query("""
        SELECT p FROM DocumentPermission p
        JOIN FETCH p.sharedWith sw
        WHERE p.document.id = :documentId
        ORDER BY p.updatedAt DESC
        """)
    List<DocumentPermission> findByDocumentId(@Param("documentId") Long documentId);

    @Query("""
        SELECT COUNT(DISTINCT p.document.id) FROM DocumentPermission p
        WHERE p.sharedBy.id = :userId
          AND p.revoked = false
          AND (p.expiresAt IS NULL OR p.expiresAt > :now)
          AND p.document.deleted = false
        """)
    long countDistinctActiveSharedByUser(@Param("userId") Long userId, @Param("now") Instant now);

    @Query("""
        SELECT COUNT(p) FROM DocumentPermission p
        WHERE p.sharedWith.id = :userId
          AND p.revoked = false
          AND (p.expiresAt IS NULL OR p.expiresAt > :now)
          AND p.document.deleted = false
        """)
    long countActiveSharedWithUser(@Param("userId") Long userId, @Param("now") Instant now);

    void deleteByDocumentId(Long documentId);
}
