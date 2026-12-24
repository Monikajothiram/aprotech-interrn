package com.smartvault.exception;

import org.springframework.http.HttpStatus;

public class IntegrityVerificationException extends SmartVaultException {
    public IntegrityVerificationException(String message, Throwable cause) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "INTEGRITY_FAILURE", message, cause);
    }

    public IntegrityVerificationException(String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, "INTEGRITY_FAILURE", message);
    }
}
