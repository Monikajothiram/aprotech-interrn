package com.smartvault.repository;

import com.smartvault.entity.Folder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FolderRepository extends JpaRepository<Folder, Long> {
    Optional<Folder> findByFolderUuid(String folderUuid);
    Optional<Folder> findByFolderUuidAndOwnerId(String folderUuid, Long ownerId);
    List<Folder> findByOwnerIdAndParentIsNullAndDeletedFalseOrderByNameAsc(Long ownerId);
    List<Folder> findByOwnerIdAndParentIdAndDeletedFalseOrderByNameAsc(Long ownerId, Long parentId);
    List<Folder> findByOwnerIdAndDeletedFalseOrderByNameAsc(Long ownerId);
    List<Folder> findByOwnerIdAndDeletedTrueOrderByDeletedAtDesc(Long ownerId);
    List<Folder> findByParentIdAndOwnerId(Long parentId, Long ownerId);
    long countByOwnerIdAndDeletedFalse(Long ownerId);
    boolean existsByOwnerIdAndParentIdAndNameIgnoreCaseAndDeletedFalse(Long ownerId, Long parentId, String name);
    boolean existsByOwnerIdAndParentIsNullAndNameIgnoreCaseAndDeletedFalse(Long ownerId, String name);
}
