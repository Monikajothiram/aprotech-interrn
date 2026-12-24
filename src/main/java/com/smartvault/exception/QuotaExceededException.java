package com.smartvault.exception;

import org.springframework.http.HttpStatus;

public class QuotaExceededException extends SmartVaultException {
    public QuotaExceededException(String message) {
        super(HttpStatus.PAYLOAD_TOO_LARGE, "QUOTA_EXCEEDED", message);
    }
}
