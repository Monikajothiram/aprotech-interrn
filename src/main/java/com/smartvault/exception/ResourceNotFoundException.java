package com.smartvault.exception;

import org.springframework.http.HttpStatus;

public class ResourceNotFoundException extends SmartVaultException {
    public ResourceNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }
}
