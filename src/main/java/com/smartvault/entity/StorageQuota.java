package com.smartvault.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "storage_quotas")
public class StorageQuota {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "quota_bytes", nullable = false)
    private long quotaBytes;

    @Column(name = "used_bytes", nullable = false)
    private long usedBytes = 0L;

    @Column(name = "last_notified_threshold", nullable = false)
    private int lastNotifiedThreshold = 0;

    @Version
    @Column(name = "version", nullable = false)
    private long version = 0L;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    protected void onSave() {
        this.updatedAt = Instant.now();
    }

    public StorageQuota() {
    }

    public StorageQuota(User user, long quotaBytes) {
        this.user = user;
        this.quotaBytes = quotaBytes;
        this.usedBytes = 0L;
    }

    public long getRemainingBytes() {
        return Math.max(0L, quotaBytes - usedBytes);
    }

    public double getUsagePercentage() {
        if (quotaBytes <= 0) {
            return usedBytes > 0 ? 100.0 : 0.0;
        }
        return Math.min(100.0, (usedBytes * 100.0) / quotaBytes);
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public long getQuotaBytes() {
        return quotaBytes;
    }

    public void setQuotaBytes(long quotaBytes) {
        this.quotaBytes = quotaBytes;
    }

    public long getUsedBytes() {
        return usedBytes;
    }

    public void setUsedBytes(long usedBytes) {
        this.usedBytes = Math.max(0L, usedBytes);
    }

    public int getLastNotifiedThreshold() {
        return lastNotifiedThreshold;
    }

    public void setLastNotifiedThreshold(int lastNotifiedThreshold) {
        this.lastNotifiedThreshold = lastNotifiedThreshold;
    }

    public long getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
