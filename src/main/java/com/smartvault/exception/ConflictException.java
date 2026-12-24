package com.smartvault.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends SmartVaultException {
    public ConflictException(String errorCode, String message) {
        super(HttpStatus.CONFLICT, errorCode, message);
    }
}
