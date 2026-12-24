package com.smartvault.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "document_versions",
       uniqueConstraints = @UniqueConstraint(columnNames = {"document_id", "version_number"}))
public class DocumentVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "version_uuid", nullable = false, unique = true, length = 36)
    private String versionUuid;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "document_id", nullable = false)
    private Document document;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "mime_type", nullable = false, length = 120)
    private String mimeType;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "encrypted_size_bytes", nullable = false)
    private long encryptedSizeBytes;

    @Column(name = "storage_path", nullable = false, unique = true, length = 255)
    private String storagePath;

    @Column(name = "sha256_checksum", nullable = false, length = 64)
    private String sha256Checksum;

    @Column(name = "encryption_algorithm", nullable = false, length = 40)
    private String encryptionAlgorithm = "AES/GCM/NoPadding";

    @Column(name = "file_iv_base64", nullable = false, length = 64)
    private String fileIvBase64;

    @Column(name = "wrapped_dek_base64", nullable = false, length = 255)
    private String wrappedDekBase64;

    @Column(name = "dek_iv_base64", nullable = false, length = 64)
    private String dekIvBase64;

    @Column(name = "master_key_version", nullable = false, length = 32)
    private String masterKeyVersion;

    @Column(name = "change_description", length = 500)
    private String changeDescription;

    @Column(name = "restored_from_version")
    private Integer restoredFromVersion;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by_id", nullable = false)
    private User uploadedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.versionUuid == null) {
            this.versionUuid = UUID.randomUUID().toString();
        }
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getVersionUuid() {
        return versionUuid;
    }

    public void setVersionUuid(String versionUuid) {
        this.versionUuid = versionUuid;
    }

    public Document getDocument() {
        return document;
    }

    public void setDocument(Document document) {
        this.document = document;
    }

    public int getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(int versionNumber) {
        this.versionNumber = versionNumber;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public String getMimeType() {
        return mimeType;
    }

    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public long getEncryptedSizeBytes() {
        return encryptedSizeBytes;
    }

    public void setEncryptedSizeBytes(long encryptedSizeBytes) {
        this.encryptedSizeBytes = encryptedSizeBytes;
    }

    public String getStoragePath() {
        return storagePath;
    }

    public void setStoragePath(String storagePath) {
        this.storagePath = storagePath;
    }

    public String getSha256Checksum() {
        return sha256Checksum;
    }

    public void setSha256Checksum(String sha256Checksum) {
        this.sha256Checksum = sha256Checksum;
    }

    public String getEncryptionAlgorithm() {
        return encryptionAlgorithm;
    }

    public void setEncryptionAlgorithm(String encryptionAlgorithm) {
        this.encryptionAlgorithm = encryptionAlgorithm;
    }

    public String getFileIvBase64() {
        return fileIvBase64;
    }

    public void setFileIvBase64(String fileIvBase64) {
        this.fileIvBase64 = fileIvBase64;
    }

    public String getWrappedDekBase64() {
        return wrappedDekBase64;
    }

    public void setWrappedDekBase64(String wrappedDekBase64) {
        this.wrappedDekBase64 = wrappedDekBase64;
    }

    public String getDekIvBase64() {
        return dekIvBase64;
    }

    public void setDekIvBase64(String dekIvBase64) {
        this.dekIvBase64 = dekIvBase64;
    }

    public String getMasterKeyVersion() {
        return masterKeyVersion;
    }

    public void setMasterKeyVersion(String masterKeyVersion) {
        this.masterKeyVersion = masterKeyVersion;
    }

    public String getChangeDescription() {
        return changeDescription;
    }

    public void setChangeDescription(String changeDescription) {
        this.changeDescription = changeDescription;
    }

    public Integer getRestoredFromVersion() {
        return restoredFromVersion;
    }

    public void setRestoredFromVersion(Integer restoredFromVersion) {
        this.restoredFromVersion = restoredFromVersion;
    }

    public User getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(User uploadedBy) {
        this.uploadedBy = uploadedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
