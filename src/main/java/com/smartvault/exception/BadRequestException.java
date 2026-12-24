package com.smartvault.exception;

import org.springframework.http.HttpStatus;

public class BadRequestException extends SmartVaultException {
    public BadRequestException(String errorCode, String message) {
        super(HttpStatus.BAD_REQUEST, errorCode, message);
    }
}
