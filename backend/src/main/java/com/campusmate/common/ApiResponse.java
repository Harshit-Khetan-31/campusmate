package com.campusmate.common;

/**
 * The one envelope every endpoint returns: {@code {success, data, error}} (contracts/API.md).
 * Generic so the same shape wraps any payload type.
 */
public record ApiResponse<T>(boolean success, T data, ApiError error) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static <T> ApiResponse<T> fail(ApiError error) {
        return new ApiResponse<>(false, null, error);
    }
}
