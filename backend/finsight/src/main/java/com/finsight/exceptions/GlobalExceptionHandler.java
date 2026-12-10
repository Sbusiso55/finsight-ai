package com.finsight.exceptions;

// Turns every error into a short, friendly message for the user.
// The full technical details only go to the backend logs, never to the browser.

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger logger =
            LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<String> handleInvalidCredentials(
            InvalidCredentialsException exception) {

        logger.warn("Login attempt failed: invalid credentials");

        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body("Invalid email or password");
    }

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<Map<String, String>> handleTooManyLoginAttempts(
            TooManyLoginAttemptsException exception) {

        logger.warn("Login blocked: too many failed attempts");

        return ResponseEntity
                .status(HttpStatus.TOO_MANY_REQUESTS)
                .body(Map.of("message",
                        "Too many failed sign-in attempts. Please wait 15 minutes and try again."));
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrityViolation(
            org.springframework.dao.DataIntegrityViolationException exception) {

        logger.warn("Database constraint violation: {}", exception.getMostSpecificCause().getMessage());

        String message = "The information provided is invalid or conflicts with existing data.";

        String cause = exception.getMostSpecificCause().getMessage();

        if (cause != null && cause.contains("value too long")) {
            message = "One or more fields exceed the allowed length.";
        } else if (cause != null && cause.contains("not-null constraint")) {
            message = "A required field is missing.";
        } else if (cause != null && cause.contains("duplicate key")) {
            message = "This record already exists.";
        }

        return ResponseEntity.badRequest().body(message);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleIllegalArgument(
            IllegalArgumentException exception) {

        return ResponseEntity
                .badRequest()
                .body(exception.getMessage());
    }

    /** Broken or unreadable JSON in the request body. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableBody(
            HttpMessageNotReadableException exception) {

        logger.warn("Unreadable request body: {}", exception.getMostSpecificCause().getMessage());

        return ResponseEntity.badRequest()
                .body(Map.of("message", "The request couldn't be read. Check the details and try again."));
    }

    /** A value in the URL has the wrong type, e.g. letters where a number is expected. */
    @ExceptionHandler(TypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatch(TypeMismatchException exception) {

        logger.warn("Request parameter type mismatch: {}", exception.getMessage());

        return ResponseEntity.badRequest()
                .body(Map.of("message", "One of the values in the request is invalid."));
    }

    /**
     * Everything else. Known Spring errors (404, 403 from ownership checks, missing
     * parameters, wrong method) keep their real status code. Anything unexpected
     * becomes a 500 with a short reference code, and the full stack trace is logged.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleEverythingElse(
            Exception exception, HttpServletRequest request) {

        if (exception instanceof ErrorResponse errorResponse) {
            HttpStatusCode status = errorResponse.getStatusCode();
            String message = defaultMessage(status);

            if (exception instanceof ResponseStatusException rse && rse.getReason() != null) {
                message = rse.getReason();
            }

            if (status.is5xxServerError()) {
                logger.error("Request {} {} failed", request.getMethod(), request.getRequestURI(), exception);
            } else {
                logger.debug("Request {} {} returned {}", request.getMethod(), request.getRequestURI(), status);
            }

            return ResponseEntity.status(status).body(Map.of("message", message));
        }

        String reference = UUID.randomUUID().toString().substring(0, 8);
        logger.error("Unexpected error [ref {}] on {} {}",
                reference, request.getMethod(), request.getRequestURI(), exception);

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("message",
                        "Something went wrong on our side. Please try again. (Ref: " + reference + ")"));
    }

    private String defaultMessage(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "The request is invalid. Check the details and try again.";
            case 401 -> "Please sign in to continue.";
            case 403 -> "You don't have access to this.";
            case 404 -> "We couldn't find what you were looking for.";
            case 405 -> "This action isn't allowed here.";
            case 413 -> "The file is too large.";
            case 415 -> "This type of content isn't supported.";
            default -> status.is5xxServerError()
                    ? "Something went wrong on our side. Please try again."
                    : "The request couldn't be completed.";
        };
    }
}
