package com.smartvault.dto;

import com.smartvault.entity.PermissionType;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public class UpdatePermissionRequest {

    @NotNull(message = "Permission type is required.")
    private PermissionType permissionType;

    private Instant expiresAt;

    public PermissionType getPermissionType() {
        return permissionType;
    }

    public void setPermissionType(PermissionType permissionType) {
        this.permissionType = permissionType;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }
}
