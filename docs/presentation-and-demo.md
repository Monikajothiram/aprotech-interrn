# SmartVault – Internship Presentation Outline & 5-Minute Live Demo Script

## Presentation Outline (10 Slides)
1. **Title Slide:** SmartVault – Secure Document Management & Access Control Platform.
2. **Problem Statement:** Risks of plaintext storage, IDOR, weak uploads, and missing audit trails.
3. **Objectives & Scope:** Encryption at rest, RBAC, sharing, versioning, auditability, PDFBox reporting.
4. **Technology Stack:** Java 21, Spring Boot 3.5.16, Spring Security, MySQL 8.4, Flyway, Thymeleaf, Bootstrap 5, Chart.js, PDFBox, Docker.
5. **Layered Architecture:** Controllers → Services → Encryption/Storage/Repositories → MySQL.
6. **AES-256-GCM Envelope Encryption:** Per-version DEK, Master Key wrapping, 96-bit IV, 128-bit GCM tag, AAD binding, SHA-256 check.
7. **Access Control & Hardening:** Owner-only resharing, admin privacy boundary, pessimistic quota locking, CSP, CSRF, magic-byte validation.
8. **Live Demo Walkthrough:** (See script below.)
9. **Testing & Verification:** 30 mandatory scenarios verified via JUnit 5 & Spring Boot MockMvc.
10. **Limitations, Future Work & Conclusion:** Server-side vs E2EE, ClamAV integration, automated key re-wrapping CLI, TOTP 2FA.

## Five-Minute Live Demo Script
- **0:00 – 0:45 | Architecture & Auth:** Open `/` landing page, highlight AES-256-GCM envelope encryption badge, register a new user (or sign in), note password complexity and CSRF protection.
- **0:45 – 1:45 | Encrypted Upload & Disk Proof:** Upload a PDF/TXT file via drag-and-drop on **My Documents**. Open `smartvault-storage/` folder to show only UUID-named `.enc` ciphertext exists — no plaintext or original filename on disk.
- **1:45 – 2:30 | Versioning & Safe Preview:** Open **Version History**, upload v2, show SHA-256 checksum & master key version `v1`, restore v1 to create v3 without losing history. Preview document safely in-app.
- **2:30 – 3:30 | Sharing & Access Control:** Share the document with a second user as **View Only**. Log in as recipient, show preview works while download is blocked (and view-only screenshot notice appears). Revoke from owner account.
- **3:30 – 4:15 | Recycle Bin & Reports:** Soft-delete a file, restore it from Recycle Bin, then generate a branded **Document Inventory PDF** via Apache PDFBox.
- **4:15 – 5:00 | Admin Dashboard & Audits:** Sign in as Admin, show live Chart.js upload trends, failed login stats, **Document Metadata** privacy boundary (no content access), adjust a user quota, and inspect append-only **System Audit Logs**.
