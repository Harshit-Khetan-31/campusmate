package com.campusmate.common;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Maps every exception to the {@link ApiResponse} envelope. Never returns a stack trace. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(CampusMateException.class)
    ResponseEntity<ApiResponse<Void>> handle(CampusMateException e) {
        return respond(e.code(), e.getMessage(), Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiResponse<Void>> handle(MethodArgumentNotValidException e) {
        Map<String, String> fields = new LinkedHashMap<>();
        e.getBindingResult().getFieldErrors().forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
        return respond(ErrorCode.VALIDATION_FAILED, "Some fields are not valid.", fields);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiResponse<Void>> handle(HttpMessageNotReadableException e) {
        return respond(ErrorCode.VALIDATION_FAILED, "Request body is missing or not valid JSON.", Map.of());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ApiResponse<Void>> handle(MaxUploadSizeExceededException e) {
        return respond(ErrorCode.FILE_TOO_LARGE, "File is too large (files up to 2 MB, photos up to 5 MB).", Map.of());
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestPartException.class, MultipartException.class})
    ResponseEntity<ApiResponse<Void>> badRequest(Exception e) {
        return respond(ErrorCode.VALIDATION_FAILED, "The request is missing something or has a wrong value.", Map.of());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ApiResponse<Void>> wrongMethod(HttpRequestMethodNotSupportedException e) {
        return ResponseEntity.status(405)
                .body(ApiResponse.fail(new ApiError("VALIDATION_FAILED", "That method is not allowed here.", Map.of())));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ApiResponse<Void>> handle(NoResourceFoundException e) {
        return respond(ErrorCode.NOT_FOUND, "Not found.", Map.of());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiResponse<Void>> handle(Exception e) {
        log.error("Unhandled error", e);
        return respond(ErrorCode.INTERNAL_ERROR, "Something went wrong on our side.", Map.of());
    }

    private static ResponseEntity<ApiResponse<Void>> respond(ErrorCode code, String message, Map<String, String> fields) {
        return ResponseEntity.status(code.status()).body(ApiResponse.fail(new ApiError(code.name(), message, fields)));
    }
}
