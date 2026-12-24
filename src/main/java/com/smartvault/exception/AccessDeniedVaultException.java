package com.smartvault.exception;

import org.springframework.http.HttpStatus;

public class AccessDeniedVaultException extends SmartVaultException {
    public AccessDeniedVaultException(String message) {
        super(HttpStatus.FORBIDDEN, "ACCESS_DENIED", message);
    }
}
