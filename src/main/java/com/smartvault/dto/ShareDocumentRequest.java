package com.smartvault.dto;

import com.smartvault.entity.PermissionType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public class ShareDocumentRequest {

    @NotBlank(message = "Recipient email is required.")
    @Email(message = "Please enter a valid recipient email.")
    private String recipientEmail;

    @NotNull(message = "Permission type is required.")
    private PermissionType permissionType;

    private Instant expiresAt;

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public void setRecipientEmail(String recipientEmail) {
        this.recipientEmail = recipientEmail;
    }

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
