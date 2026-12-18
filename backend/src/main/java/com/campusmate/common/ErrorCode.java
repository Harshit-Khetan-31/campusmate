package com.campusmate.common;

import org.springframework.http.HttpStatus;

/** Error codes from contracts/API.md, each with the HTTP status it maps to. */
public enum ErrorCode {
    VALIDATION_FAILED(HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED),
    FORBIDDEN(HttpStatus.FORBIDDEN),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    NO_DATA(HttpStatus.CONFLICT),
    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE),
    UNSUPPORTED_FILE(HttpStatus.UNSUPPORTED_MEDIA_TYPE),
    IMPORT_INVALID(HttpStatus.UNPROCESSABLE_ENTITY),
    AI_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    EMAIL_TAKEN(HttpStatus.CONFLICT),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
