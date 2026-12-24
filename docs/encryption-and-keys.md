# SmartVault Cryptographic Architecture & Key Management Guide

> **Important Security Clarification:** SmartVault implements **server-side envelope encryption at rest**, NOT zero-knowledge end-to-end encryption (E2EE). The application server unwraps data encryption keys in memory when authorizing previews, downloads, or version restorations.

## 1. Encryption Design (AES-256-GCM Envelope Encryption)

Each uploaded document version is encrypted independently before persisting to disk:

1. Compute the **SHA-256** hex digest of the plaintext file content.
2. Generate a unique **256-bit Data Encryption Key (DEK)** using `SecureRandom`.
3. Generate a unique **96-bit (12-byte) GCM nonce/IV** for encrypting the file content.
4. Bind **Associated Authenticated Data (AAD)** to the file encryption:
   `smartvault|file|{documentUuid}|{versionUuid}|{versionNumber}`
5. Encrypt plaintext using **AES/GCM/NoPadding** with a **128-bit authentication tag**.
6. Generate a second unique **96-bit nonce/IV** for wrapping the DEK with the active **256-bit Master Key (KEK)**.
7. Bind AAD to the DEK wrap:
   `smartvault|dek|{documentUuid}|{versionUuid}|{masterKeyVersion}`
8. Persist ONLY the ciphertext bytes to `{SMARTVAULT_STORAGE_ROOT}/{h1}/{h2}/{versionUuid}.enc`.
9. Store metadata (`file_iv_base64`, `wrapped_dek_base64`, `dek_iv_base64`, `master_key_version`, `sha256_checksum`) in `document_versions`. Unwrapped DEKs are never stored in the database and are zeroed in memory after use.

## 2. Generating a Master Key

**Windows (PowerShell):**
```powershell
.\scripts\generate-master-key.ps1
```

**Linux / macOS:**
```bash
sh scripts/generate-master-key.sh
# or
openssl rand -base64 32
```

Set `SMARTVAULT_MASTER_KEY` in `.env` or your runtime secret manager. Never commit `.env` or keys to Git.

## 3. Backup & Recovery

To recover SmartVault completely after host failure, you MUST back up all three components separately:

1. **MySQL database dump** (`mysqldump --single-transaction smartvault > smartvault.sql`) — holds wrapped DEKs, IVs, checksums, users, folders, permissions, and audit logs.
2. **Encrypted storage volume** (`smartvault-storage/` or Docker volume `smartvault_encrypted_storage`) — holds `.enc` ciphertext blobs.
3. **Master key(s)** (`SMARTVAULT_MASTER_KEY` and any entries in `SMARTVAULT_PREVIOUS_MASTER_KEYS`) — stored securely in a separate offline vault or secret manager.

If the master key is lost, encrypted files **cannot** be decrypted.

## 4. Key Rotation Strategy & Limitations

- Every `document_versions` row records its `master_key_version` (e.g., `v1`).
- To rotate to `v2`:
  1. Generate a new 256-bit key.
  2. Move the old `v1` key into `SMARTVAULT_PREVIOUS_MASTER_KEYS=v1=<oldBase64Key>`.
  3. Set `SMARTVAULT_MASTER_KEY=<newBase64Key>` and `SMARTVAULT_MASTER_KEY_VERSION=v2`.
  4. New uploads and restored versions are immediately wrapped with `v2`, while existing `v1` documents continue decrypting seamlessly.
- **Current limitation:** SmartVault does not yet include an automated background re-wrapping CLI job to migrate old `document_versions` rows from `v1` to `v2`. Existing keys must remain configured in `SMARTVAULT_PREVIOUS_MASTER_KEYS` until versions are re-encrypted or replaced.
