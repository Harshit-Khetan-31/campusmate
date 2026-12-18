package com.campusmate.common;

/** Thrown by services for any expected failure; the handler turns it into the error envelope. */
public class CampusMateException extends RuntimeException {

    private final ErrorCode code;

    public CampusMateException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
