package com.skala.record.exception;

import org.springframework.http.HttpStatus;

public class MealAnalysisException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public MealAnalysisException(
            HttpStatus status,
            String code,
            String message
    ) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public MealAnalysisException(
            HttpStatus status,
            String code,
            String message,
            Throwable cause
    ) {
        super(message, cause);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }
}
