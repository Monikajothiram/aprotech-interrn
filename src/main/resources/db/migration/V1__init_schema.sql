-- ============================================================================
-- SmartVault Initial Database Schema (Flyway V1)
-- Compatible with MySQL 8.0, MySQL 8.4 LTS, and H2 (MODE=MySQL) for tests.
-- All timestamps are stored in UTC.
-- ============================================================================

CREATE TABLE roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    description VARCHAR(255),
    CONSTRAINT uk_roles_name UNIQUE (name)
);

CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_uuid VARCHAR(36) NOT NULL,
    email VARCHAR(190) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    failed_login_attempts INT NOT NULL DEFAULT 0,
    locked_until DATETIME(6) NULL,
    last_login_at DATETIME(6) NULL,
    password_changed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_users_uuid UNIQUE (user_uuid),
    CONSTRAINT uk_users_email UNIQUE (email)
);

CREATE INDEX idx_users_active ON users(active);

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id) REFERENCES roles(id) ON DELETE RESTRICT
);

CREATE TABLE user_preferences (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    theme VARCHAR(20) NOT NULL DEFAULT 'light',
    timezone VARCHAR(64) NOT NULL DEFAULT 'UTC',
    default_view VARCHAR(20) NOT NULL DEFAULT 'list',
    items_per_page INT NOT NULL DEFAULT 20,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_user_preferences_user UNIQUE (user_id),
    CONSTRAINT fk_user_preferences_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE storage_quotas (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    quota_bytes BIGINT NOT NULL,
    used_bytes BIGINT NOT NULL DEFAULT 0,
    last_notified_threshold INT NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_storage_quotas_user UNIQUE (user_id),
    CONSTRAINT fk_storage_quotas_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_storage_quota_positive CHECK (quota_bytes >= 0),
    CONSTRAINT chk_storage_used_non_negative CHECK (used_bytes >= 0)
);

CREATE TABLE folders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    folder_uuid VARCHAR(36) NOT NULL,
    name VARCHAR(150) NOT NULL,
    owner_id BIGINT NOT NULL,
    parent_id BIGINT NULL,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_folders_uuid UNIQUE (folder_uuid),
    CONSTRAINT fk_folders_owner FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_folders_parent FOREIGN KEY (parent_id) REFERENCES folders(id) ON DELETE RESTRICT
);

CREATE INDEX idx_folders_owner_parent_deleted ON folders(owner_id, parent_id, deleted);
CREATE INDEX idx_folders_owner_deleted ON folders(owner_id, deleted);

CREATE TABLE documents (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    document_uuid VARCHAR(36) NOT NULL,
    title VARCHAR(200) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    file_extension VARCHAR(16) NOT NULL,
    mime_type VARCHAR(120) NOT NULL,
    category VARCHAR(40) NOT NULL,
    current_size_bytes BIGINT NOT NULL,
    total_versions_size_bytes BIGINT NOT NULL,
    current_version_number INT NOT NULL DEFAULT 1,
    owner_id BIGINT NOT NULL,
    folder_id BIGINT NULL,
    favorite BOOLEAN NOT NULL DEFAULT FALSE,
    deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at DATETIME(6) NULL,
    last_accessed_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_documents_uuid UNIQUE (document_uuid),
    CONSTRAINT fk_documents_owner FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_documents_folder FOREIGN KEY (folder_id) REFERENCES folders(id) ON DELETE RESTRICT
);

CREATE INDEX idx_documents_owner_deleted ON documents(owner_id, deleted);
CREATE INDEX idx_documents_owner_folder_deleted ON documents(owner_id, folder_id, deleted);
CREATE INDEX idx_documents_owner_favorite ON documents(owner_id, favorite, deleted);
CREATE INDEX idx_documents_category ON documents(category);
CREATE INDEX idx_documents_created_at ON documents(created_at);

CREATE TABLE document_versions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    version_uuid VARCHAR(36) NOT NULL,
    document_id BIGINT NOT NULL,
    version_number INT NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    mime_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    encrypted_size_bytes BIGINT NOT NULL,
    storage_path VARCHAR(255) NOT NULL,
    sha256_checksum VARCHAR(64) NOT NULL,
    encryption_algorithm VARCHAR(40) NOT NULL DEFAULT 'AES/GCM/NoPadding',
    file_iv_base64 VARCHAR(64) NOT NULL,
    wrapped_dek_base64 VARCHAR(255) NOT NULL,
    dek_iv_base64 VARCHAR(64) NOT NULL,
    master_key_version VARCHAR(32) NOT NULL,
    change_description VARCHAR(500),
    restored_from_version INT NULL,
    uploaded_by_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_doc_versions_uuid UNIQUE (version_uuid),
    CONSTRAINT uk_doc_versions_doc_num UNIQUE (document_id, version_number),
    CONSTRAINT uk_doc_versions_storage_path UNIQUE (storage_path),
    CONSTRAINT fk_doc_versions_document FOREIGN KEY (document_id) REFERENCES documents(id) ON DELETE CASCADE,
    CONSTRAINT fk_doc_versions_uploader FOREIGN KEY (uploaded_by_id) REFERENCES users(id) ON DELETE RESTRICT
);

CREATE INDEX idx_doc_versions_document ON document_versions(document_id);

CREATE TABLE document_permissions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    permission_uuid VARCHAR(36) NOT NULL,
    document_id BIGINT NOT NULL,
    shared_by_id BIGINT NOT NULL,
    shared_with_id BIGINT NOT NULL,
    permission_type VARCHAR(20) NOT NULL,
    expires_at DATETIME(6) NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    revoked_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_doc_perm_uuid UNIQUE (permission_uuid),
    CONSTRAINT uk_doc_perm_doc_recipient UNIQUE (document_id, shared_with_id),
    CONSTRAINT fk_doc_perm_document FOREIGN KEY (document_id) REFERENCES documents(id) ON DELETE CASCADE,
    CONSTRAINT fk_doc_perm_shared_by FOREIGN KEY (shared_by_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_doc_perm_shared_with FOREIGN KEY (shared_with_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_doc_perm_recipient ON document_permissions(shared_with_id, revoked);
CREATE INDEX idx_doc_perm_shared_by ON document_permissions(shared_by_id, revoked);

CREATE TABLE notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    notification_uuid VARCHAR(36) NOT NULL,
    user_id BIGINT NOT NULL,
    type VARCHAR(50) NOT NULL,
    title VARCHAR(150) NOT NULL,
    message VARCHAR(600) NOT NULL,
    resource_type VARCHAR(40),
    resource_uuid VARCHAR(36),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    read_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_notifications_uuid UNIQUE (notification_uuid),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX idx_notifications_user_read ON notifications(user_id, is_read, created_at);

CREATE TABLE audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_uuid VARCHAR(36) NOT NULL,
    user_id BIGINT NULL,
    user_email VARCHAR(190),
    action VARCHAR(60) NOT NULL,
    resource_type VARCHAR(40),
    resource_id VARCHAR(100),
    result VARCHAR(20) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    ip_address VARCHAR(64),
    user_agent VARCHAR(255),
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_audit_logs_event_uuid UNIQUE (event_uuid)
);

CREATE INDEX idx_audit_logs_user ON audit_logs(user_id, created_at);
CREATE INDEX idx_audit_logs_action ON audit_logs(action, created_at);
CREATE INDEX idx_audit_logs_created_at ON audit_logs(created_at);

-- Seed system roles
INSERT INTO roles (name, description) VALUES ('ROLE_USER', 'Standard SmartVault user with personal document vault');
INSERT INTO roles (name, description) VALUES ('ROLE_ADMIN', 'System administrator for accounts, quotas, metadata, and security events');
