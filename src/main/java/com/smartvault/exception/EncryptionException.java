package com.smartvault.exception;

import org.springframework.http.HttpStatus;

public class EncryptionException extends SmartVaultException {
    public EncryptionException(String message) {
        super(HttpStatus.INTERNAL_SERVER_ERROR, "ENCRYPTION_ERROR", message);
    }

    public EncryptionException(String message, Throwable cause) {
        super(HttpStatus.INTERNAL_SERVER_ERROR, "ENCRYPTION_ERROR", message, cause);
    }
}
