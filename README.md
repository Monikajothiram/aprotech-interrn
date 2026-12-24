# SmartVault – Secure Document Management & Access Control Platform

SmartVault is a full-stack, security-focused document management platform built with **Java 21 LTS**, **Spring Boot 3.5.16**, **Spring Security**, **MySQL 8.4 LTS**, **Flyway**, **Thymeleaf**, **Bootstrap 5**, **Lucide Icons**, **Chart.js**, **Apache PDFBox 3.0.8**, and **AES-256-GCM envelope encryption**.

> **Environment Note:** Development environment inspected had OpenJDK 25.0.2 LTS (compiled cleanly with `--release 21`), Git 2.53.0, MySQL Server 8.0.46 running locally, and Docker CLI 29.8.0 (daemon stopped). Maven Wrapper 3.9.9 is bundled inside this repository so no global Maven install is required.

## Key Features
- **AES-256-GCM Envelope Encryption at Rest:** Every document version receives a unique 256-bit Data Encryption Key (DEK), unique 96-bit nonces, 128-bit GCM auth tag, AAD binding to document/version IDs, Master Key wrapping, and constant-time SHA-256 integrity verification on decrypt. *(Server-side encryption at rest, not zero-knowledge E2EE.)*
- **Authentication & Authorization:** Spring Security session-based auth, BCrypt (cost 12), CSRF protection, strict Content Security Policy (zero inline JS), session fixation protection, brute-force rate limiting & lockout, immediate active-session invalidation on deactivation, and strict `USER` / `ADMIN` RBAC.
- **Document & Folder Management:** Drag-and-drop multi-upload with XHR progress, nested folders with circular hierarchy prevention, magic-byte & OOXML validation, rename/move/favorite, search, category/date filters, sorting, list/grid views, pagination, and safe inline previews (PDF, PNG/JPG, TXT/CSV).
- **Sharing & Permissions:** Controlled exact-email lookup, View-Only vs. Download permissions, optional UTC expiration, update/revoke access, no unauthorized resharing, and strict admin privacy boundary (admins cannot decrypt private document contents).
- **Version History & Recycle Bin:** Non-destructive version uploads, history inspection with SHA-256 checksums, restore previous version as new current version, soft delete, restore, permanent deletion (removes `.enc` blobs post-commit & frees quota), and compensating rollback cleanup.
- **Quotas, Notifications & Audit Logs:** Pessimistic DB locking (`SELECT ... FOR UPDATE`) on `storage_quotas` to block concurrent quota bypass, 80%/95% alerts, in-app notifications, and append-only audit logs.
- **Analytics & PDF Reports:** Real database-driven Chart.js dashboards for Users and Admins plus 7 branded Apache PDFBox reports (3 user reports, 4 admin reports).
- **OpenAPI / Swagger & Postman:** Compatible `springdoc-openapi-starter-webmvc-ui:2.10.3` (enabled in `dev`, disabled by default in `prod`) and [docs/postman_collection.json](docs/postman_collection.json).

## Documentation & Deliverables
- [Project Report & Mermaid Diagrams (Architecture, ER, Encryption, Use Case)](docs/project-report.md)
- [Cryptographic Architecture, Key Generation, Backup & Rotation](docs/encryption-and-keys.md)
- [User & Administrator Manual](docs/user-and-admin-manual.md)
- [Test Case Report (30 Mandatory Scenarios)](docs/test-case-report.md)
- [Internship Presentation Outline & 5-Minute Demo Script](docs/presentation-and-demo.md)
- [Postman API Collection](docs/postman_collection.json)

## Quick Start (Option A: One-Click Local Startup on Windows – Recommended for Demo)
1. Ensure **Java 21+** (or Microsoft OpenJDK 25) and **MySQL 8.0 / 8.4** are installed and running.
2. Copy `.env.example` to `.env` (`.env` is gitignored and never pushed to GitHub):
   ```powershell
   Copy-Item .env.example .env
   ```
3. Generate a 256-bit AES master encryption key (do **not** regenerate this later if you have encrypted documents you want to keep):
   ```powershell
   .\scripts\generate-master-key.ps1
   ```
4. Fill in `.env` with your MySQL credentials (`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`), `SMARTVAULT_MASTER_KEY`, and initial admin bootstrap credentials (`SMARTVAULT_ADMIN_EMAIL`, `SMARTVAULT_ADMIN_PASSWORD` — minimum 12 characters).
5. **Start SmartVault:** Double-click **`start-smartvault.bat`** in the project root.
   - Automatically detects Java and sets `JAVA_HOME`.
   - Loads environment variables securely from `.env` (no hardcoded secrets).
   - Checks the `MySQL80` service, port connectivity, and database authentication.
   - Builds `target\smartvault-1.0.0.jar` automatically if missing.
   - Launches SmartVault independently in the background, waits for `/actuator/health`, and opens **http://localhost:8080** in your default browser.
6. **Stop SmartVault:** Double-click **`stop-smartvault.bat`**.
   - Safely stops only the SmartVault Java process without affecting MySQL or other applications.

> **Important:** Back up your MySQL database, `smartvault-storage/` folder, and `SMARTVAULT_MASTER_KEY` securely. Losing the master key makes encrypted files permanently unreadable.

## Quick Start (Option B: Docker Compose)
1. Copy `.env.example` to `.env`:
   ```bash
   cp .env.example .env
   ```
2. Generate a strong 256-bit master encryption key:
   - **Windows PowerShell:** `.\scripts\generate-master-key.ps1`
   - **Linux/macOS:** `sh scripts/generate-master-key.sh`
3. Update `.env` with `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `SMARTVAULT_MASTER_KEY`, and initial admin bootstrap credentials (`SMARTVAULT_ADMIN_EMAIL`, `SMARTVAULT_ADMIN_PASSWORD`).
4. Start MySQL 8.4 LTS + SmartVault:
   ```bash
   docker compose up --build -d
   ```
5. Open **http://localhost:8080**

## Quick Start (Option C: Local Manual Run)
1. Ensure **Java 21+** (or JDK 25) and **MySQL 8.0 / 8.4** are running.
2. Create a database `smartvault` and a dedicated user matching your `.env` values.
3. Export required environment variables (`DB_USERNAME`, `DB_PASSWORD`, `SMARTVAULT_MASTER_KEY`, `SMARTVAULT_ADMIN_EMAIL`, `SMARTVAULT_ADMIN_PASSWORD`).
4. Run using the bundled Maven Wrapper:
   - **Windows PowerShell:** `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`
   - **Linux/macOS:** `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`
5. To change the port, set `SERVER_PORT=9090` (default `8080`).

## Running Tests
```powershell
.\mvnw.cmd test
```
To run the live MySQL 8.4 Testcontainers test (requires Docker running):
```powershell
.\mvnw.cmd test -Dtest=MySqlTestcontainersIT
```

## Security Disclosures & Limitations
- Uses **server-side encryption at rest** (not end-to-end zero-knowledge encryption).
- No built-in antivirus/malware scanning service is bundled; integrate ClamAV before production exposure.
- View-only mode disables downloads in the app, but cannot prevent OS screenshots or screen copying.
- Database audit logs are application-append-only (not cryptographically hash-chained/WORM).
- Application-level permanent deletion unlinks files and metadata; it does not physically sanitize disk media or purge external backups.
