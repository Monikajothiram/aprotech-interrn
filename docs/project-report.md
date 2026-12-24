# SmartVault – Engineering Internship Project Report

## 1. Abstract
SmartVault is an enterprise-inspired Secure Document Management & Access Control Platform built using Java 21, Spring Boot 3.5, Spring Security, MySQL 8.4 LTS, Thymeleaf, Bootstrap 5, and AES-256-GCM envelope encryption. It enables individuals and organizations to store, organize, version, share, and audit sensitive documents securely with authenticated encryption at rest, SHA-256 integrity verification, strict role-based access control, and PDFBox reporting.

## 2. Problem Statement
Conventional file-sharing setups often store uploaded documents in plaintext inside publicly reachable directories, rely on weak filename-based access controls, lack version history, and omit accountable audit logging. This exposes sensitive files to accidental disclosure, unauthorized horizontal access (IDOR), silent corruption, and quota abuse.

## 3. Objectives
- Encrypt every uploaded document and document version independently using AES-256-GCM envelope encryption before disk storage.
- Enforce authentication, session security, CSRF protection, rate limiting, and strict backend authorization on every request.
- Provide granular document sharing (view-only vs. download, expiration, revocation) without allowing unauthorized resharing.
- Deliver non-destructive version management, soft-delete recycle bin recovery, and pessimistic-locked storage quotas.
- Maintain append-only security audit logs and generate branded PDF reports dynamically.
- Package cleanly with Docker Compose, Flyway migrations, and automated unit/integration tests.

## 4. Existing System Limitations vs. Proposed System

| Aspect | Typical Basic File Portal | SmartVault |
|--------|--------------------------|------------|
| Storage at rest | Plaintext files on disk | AES-256-GCM encrypted `.enc` blobs outside web root |
| Encryption keys | Shared static key or none | Unique 256-bit DEK per version wrapped by env Master Key |
| Integrity checks | None | 128-bit GCM auth tag + AAD binding + constant-time SHA-256 check |
| Access control | Client-side or weak ID checks | Strict backend owner/share checks; admins blocked from private contents |
| Concurrency | Race conditions bypass quotas | Pessimistic DB row lock (`SELECT ... FOR UPDATE`) on `storage_quotas` |
| File validation | Extension only | Whitelist + double-extension check + MIME + magic-byte/OOXML inspection |
| Auditability | Minimal console logs | Append-only DB audit table + `REQUIRES_NEW` persistence + PDF export |

## 5. System Architecture Diagram

```mermaid
flowchart TB
    Browser["Web Browser / REST Client"]
    SecFilter["Spring Security Filter Chain\n(CSRF, CSP, Session Fixation, AccountStatusFilter)"]
    MVC["MVC Controllers\n(Thymeleaf Views)"]
    REST["REST API Controllers\n(/api/** + OpenAPI)"]
    Services["Service Layer\n(Document, Folder, Sharing, Quota, Admin, Audit, PDFBox)"]
    Crypto["AesGcmEncryptionService\n(DEK + AES-256-GCM + SHA-256)"]
    Storage["FileStorageService\n(UUID-sharded .enc outside web root)"]
    JPA["Spring Data JPA Repositories"]
    MySQL[("MySQL 8.4 LTS\n(Flyway Managed Schema)")]

    Browser --> SecFilter
    SecFilter --> MVC
    SecFilter --> REST
    MVC --> Services
    REST --> Services
    Services --> Crypto
    Services --> Storage
    Services --> JPA
    JPA --> MySQL
```

## 6. Entity-Relationship (ER) Diagram

```mermaid
erDiagram
    ROLES ||--o{ USER_ROLES : assigns
    USERS ||--o{ USER_ROLES : has
    USERS ||--|| USER_PREFERENCES : configures
    USERS ||--|| STORAGE_QUOTAS : owns
    USERS ||--o{ FOLDERS : owns
    FOLDERS ||--o{ FOLDERS : nests
    FOLDERS ||--o{ DOCUMENTS : contains
    USERS ||--o{ DOCUMENTS : owns
    DOCUMENTS ||--o{ DOCUMENT_VERSIONS : tracks
    DOCUMENTS ||--o{ DOCUMENT_PERMISSIONS : grants
    USERS ||--o{ DOCUMENT_PERMISSIONS : shares_or_receives
    USERS ||--o{ NOTIFICATIONS : receives
    USERS ||--o{ AUDIT_LOGS : triggers

    USERS {
        bigint id PK
        varchar user_uuid UK
        varchar email UK
        varchar password_hash
        varchar full_name
        boolean active
    }
    DOCUMENTS {
        bigint id PK
        varchar document_uuid UK
        varchar title
        varchar category
        bigint current_size_bytes
        int current_version_number
        boolean deleted
    }
    DOCUMENT_VERSIONS {
        bigint id PK
        varchar version_uuid UK
        int version_number
        varchar storage_path UK
        varchar sha256_checksum
        varchar wrapped_dek_base64
        varchar master_key_version
    }
    DOCUMENT_PERMISSIONS {
        bigint id PK
        varchar permission_uuid UK
        varchar permission_type
        datetime expires_at
        boolean revoked
    }
```

## 7. Encryption Workflow Diagram

```mermaid
sequenceDiagram
    participant U as User Browser
    participant C as DocumentApiController
    participant S as DocumentService
    participant Q as StorageQuotaService
    participant E as AesGcmEncryptionService
    participant F as FileStorageService
    participant DB as MySQL

    U->>C: POST /api/documents (multipart + CSRF)
    C->>S: uploadDocument()
    S->>S: Validate extension, MIME, magic bytes, size
    S->>Q: lockAndReserve() (PESSIMISTIC_WRITE)
    Q->>DB: SELECT ... FOR UPDATE storage_quotas
    S->>E: encrypt(plaintext, docUuid, verUuid, v1)
    E->>E: SHA-256 + Generate 256-bit DEK + 96-bit IVs
    E->>E: AES-256-GCM Encrypt file + Wrap DEK with Master Key
    E-->>S: EncryptedPayload (ciphertext, IVs, wrapped DEK, hash)
    S->>F: writeEncryptedBytes(h1/h2/verUuid.enc)
    S->>DB: Save Document + DocumentVersion + AuditLog
    S-->>U: 201 Created (DocumentDto)
```

## 8. Use Case Diagram

```mermaid
flowchart LR
    Guest([Guest User]) --> UC1["Register Account"]
    Guest --> UC2["Sign In"]
    User([Standard User]) --> UC3["Upload / Download / Preview Documents"]
    User --> UC4["Organize Folders & Search"]
    User --> UC5["Share & Manage Permissions"]
    User --> UC6["Manage Versions & Recycle Bin"]
    User --> UC7["View Activity & Export PDF Reports"]
    Admin([Administrator]) --> UC8["Manage Users & Account Status"]
    Admin --> UC9["Adjust Storage Quotas"]
    Admin --> UC10["Inspect Metadata & Security Events"]
    Admin --> UC11["Export Admin PDF Reports"]
```

## 9. Security Limitations & Honest Disclosures
- **Server-side encryption at rest, not E2EE:** The server decrypts files in memory when fulfilling authorized download/preview requests.
- **No integrated antivirus/malware scanning engine:** File signature and OOXML structural validation mitigate spoofing, but ClamAV or an external scanner is recommended for production deployments.
- **View-only limitation:** Disabling downloads prevents application-level file saving, but cannot prevent OS screenshots or camera capture.
- **Audit logs:** Enforced as append-only at the application/JPA layer; not cryptographically hash-chained or WORM-protected against privileged DBA edits.
- **Deletion semantics:** Application-level permanent deletion unlinks encrypted blobs and database metadata, but does not overwrite physical SSD sectors or purge existing external backups.

## 10. Future Enhancements
- Automated background key-rewrapping CLI for seamless master key rotation.
- ClamAV malware scanning pipeline before encryption.
- Cryptographic hash-chaining on `audit_logs` for tamper evidence.
- Optional TOTP two-factor authentication (2FA).
- Presigned time-limited external sharing links with optional passphrases.
