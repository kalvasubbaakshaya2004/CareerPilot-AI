package com.careerpilot.common;

import org.springframework.http.HttpStatus;

public class AiServiceException extends RuntimeException {
    private final HttpStatus status;

    public AiServiceException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public AiServiceException(String message, HttpStatus status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}

