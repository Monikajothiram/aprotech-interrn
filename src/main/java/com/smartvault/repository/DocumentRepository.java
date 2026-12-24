package com.smartvault.repository;

import com.smartvault.entity.Document;
import com.smartvault.entity.DocumentCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    Optional<Document> findByDocumentUuid(String documentUuid);
    Optional<Document> findByDocumentUuidAndOwnerId(String documentUuid, Long ownerId);

    long countByOwnerIdAndDeletedFalse(Long ownerId);
    long countByOwnerIdAndFavoriteTrueAndDeletedFalse(Long ownerId);
    long countByOwnerIdAndDeletedTrue(Long ownerId);
    long countByDeletedFalse();
    long countByDeletedTrue();

    List<Document> findByOwnerIdAndFolderIdAndDeletedFalse(Long ownerId, Long folderId);
    List<Document> findByOwnerIdAndDeletedTrueOrderByDeletedAtDesc(Long ownerId);
    List<Document> findByOwnerIdAndDeletedFalseOrderByUpdatedAtDesc(Long ownerId);
    List<Document> findTop10ByOwnerIdAndDeletedFalseOrderByCreatedAtDesc(Long ownerId);
    List<Document> findTop10ByOwnerIdAndDeletedFalseAndLastAccessedAtIsNotNullOrderByLastAccessedAtDesc(Long ownerId);

    @Query("""
        SELECT d FROM Document d
        WHERE d.owner.id = :ownerId
          AND d.deleted = false
          AND (:hasFolderFilter = false OR (:folderId IS NULL AND d.folder IS NULL) OR d.folder.id = :folderId)
          AND (:query IS NULL OR :query = ''
               OR LOWER(d.title) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(d.originalFilename) LIKE LOWER(CONCAT('%', :query, '%')))
          AND (:category IS NULL OR d.category = :category)
          AND (:favoriteOnly = false OR d.favorite = true)
          AND (:fromDate IS NULL OR d.createdAt >= :fromDate)
          AND (:toDate IS NULL OR d.createdAt <= :toDate)
        """)
    Page<Document> searchOwnedDocuments(@Param("ownerId") Long ownerId,
                                        @Param("hasFolderFilter") boolean hasFolderFilter,
                                        @Param("folderId") Long folderId,
                                        @Param("query") String query,
                                        @Param("category") DocumentCategory category,
                                        @Param("favoriteOnly") boolean favoriteOnly,
                                        @Param("fromDate") Instant fromDate,
                                        @Param("toDate") Instant toDate,
                                        Pageable pageable);

    @Query("""
        SELECT d.category, COUNT(d), COALESCE(SUM(d.totalVersionsSizeBytes), 0)
        FROM Document d
        WHERE d.owner.id = :ownerId AND d.deleted = false
        GROUP BY d.category
        """)
    List<Object[]> aggregateByCategoryForOwner(@Param("ownerId") Long ownerId);

    @Query("""
        SELECT d.category, COUNT(d), COALESCE(SUM(d.totalVersionsSizeBytes), 0)
        FROM Document d
        WHERE d.deleted = false
        GROUP BY d.category
        """)
    List<Object[]> aggregateByCategorySystemWide();

    @Query("""
        SELECT d FROM Document d
        WHERE (:query IS NULL OR :query = ''
               OR LOWER(d.title) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(d.originalFilename) LIKE LOWER(CONCAT('%', :query, '%'))
               OR LOWER(d.owner.email) LIKE LOWER(CONCAT('%', :query, '%')))
        """)
    Page<Document> searchMetadataForAdmin(@Param("query") String query, Pageable pageable);

    @Query("SELECT d.createdAt FROM Document d WHERE d.owner.id = :ownerId AND d.createdAt >= :since")
    List<Instant> findUploadTimestampsForOwner(@Param("ownerId") Long ownerId, @Param("since") Instant since);

    @Query("SELECT d.createdAt FROM Document d WHERE d.createdAt >= :since")
    List<Instant> findUploadTimestampsSystemWide(@Param("since") Instant since);
}
