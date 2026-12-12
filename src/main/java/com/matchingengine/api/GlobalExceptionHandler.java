package com.matchingengine.api;

import ch.qos.logback.core.encoder.EchoEncoder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String,Object>> handleBadRequest(IllegalArgumentException exception){
        return ResponseEntity.badRequest().body(
                Map.of(
                        "status",400,
                        "error","Bad Request",
                        "message",exception.getMessage()
                )
        );
    }
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String,Object>> handleConflict(IllegalStateException exception){
        return ResponseEntity.status(HttpStatus.CONFLICT).body(
                Map.of(
                        "status",409,
                        "error","conflict",
                        "message",exception.getMessage()
                )
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleUnexpectedError(
            Exception exception) {

        return ResponseEntity.internalServerError().body(
                Map.of(
                        "status", 500,
                        "error", "Internal Server Error",
                        "message", "An unexpected error occurred"
                )
        );
    }
}
