package com.smartvault.repository;

import com.smartvault.entity.StorageQuota;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StorageQuotaRepository extends JpaRepository<StorageQuota, Long> {
    Optional<StorageQuota> findByUserId(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM StorageQuota q WHERE q.user.id = :userId")
    Optional<StorageQuota> findByUserIdForUpdate(@Param("userId") Long userId);

    @Query("SELECT COALESCE(SUM(q.usedBytes), 0) FROM StorageQuota q")
    long sumTotalUsedBytes();

    @Query("SELECT COALESCE(SUM(q.quotaBytes), 0) FROM StorageQuota q")
    long sumTotalQuotaBytes();

    @Query("SELECT q FROM StorageQuota q JOIN FETCH q.user ORDER BY q.usedBytes DESC")
    List<StorageQuota> findTopUsersByStorage();
}
