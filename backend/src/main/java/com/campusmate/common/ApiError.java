package com.campusmate.common;

import java.util.Map;

/** Error part of the envelope. {@code fields} maps a request field to what is wrong with it (validation only). */
public record ApiError(String code, String message, Map<String, String> fields) {

    public static ApiError of(ErrorCode code, String message) {
        return new ApiError(code.name(), message, Map.of());
    }
}
