# SmartVault – User & Administrator Manual

## Part A: Standard User Guide

1. **Register & Sign In**
   - Visit `/register` to create a standard `ROLE_USER` account (password requires 8+ chars with uppercase, lowercase, digit, and symbol).
   - Sign in at `/login`. Repeated failed attempts trigger temporary lockout.
2. **Dashboard Overview**
   - Real-time KPIs show total documents, folders, shared files, remaining storage, and recent downloads.
   - Use **Quick Upload** or **New Folder** directly from the dashboard.
3. **Uploading & Organizing Documents**
   - Go to **My Documents**, drag & drop one or multiple files (PDF, DOCX, XLSX, PPTX, TXT, CSV, PNG, JPG, JPEG up to 25 MB each).
   - Create nested folders, rename, move, favorite, search, filter by category/date, switch between List and Grid views, and paginate.
4. **Safe Previews & Downloads**
   - Preview PDF, PNG/JPG, TXT, and CSV files safely inside the modal without leaving SmartVault.
   - Download decrypts the file in memory after verifying both the AES-256-GCM authentication tag and SHA-256 checksum.
5. **Sharing & Access Control**
   - Open a document's menu → **Share & Permissions**.
   - Enter the recipient's exact registered email, click **Verify**, select **View Only** or **View & Download**, and optionally set a UTC expiration date.
   - Update or revoke access anytime under **Shared By Me**. Recipients cannot reshare files.
6. **Version Management**
   - Open **Version History** to upload a new version with a change description, download older versions, or **Restore** a previous version as a new current version (history is preserved).
7. **Recycle Bin**
   - Deleted items move to **Recycle Bin** and remain counted in storage quota until permanently deleted.
   - Restore items individually or use **Empty Recycle Bin** to permanently remove encrypted files.
8. **Reports, Notifications & Settings**
   - Export **Document Inventory**, **Storage Usage**, and **Activity History** as PDFs from **Reports**.
   - Toggle light/dark theme in the top bar or persist default view/timezone/password under **Settings**.

## Part B: Administrator Guide

1. **Admin Bootstrap**
   - Set `SMARTVAULT_ADMIN_EMAIL`, `SMARTVAULT_ADMIN_NAME`, and `SMARTVAULT_ADMIN_PASSWORD` (min 12 chars) in `.env`.
   - Start SmartVault; the initial `ROLE_ADMIN` account is created automatically if it does not already exist.
2. **Privacy Boundary**
   - Administrators manage accounts, quotas, document metadata, and security events. Administrators **cannot** view or download private document contents or unwrap encryption keys.
3. **User & Quota Management (`/admin/users`)**
   - Search users by name/email, filter Active/Disabled.
   - Click **Quota** to update storage quota (user receives a notification).
   - Click **Deactivate** to immediately block access and terminate active sessions.
4. **System Audit Logs (`/admin/audit-logs`)**
   - Filter append-only system logs by search term, result (`SUCCESS`, `FAILURE`, `DENIED`), and date range.
5. **Admin PDF Reports (`/admin/reports`)**
   - Export **User Statistics**, **Storage Utilization**, **Security Activity**, and **System Audit Summary** PDF reports.
