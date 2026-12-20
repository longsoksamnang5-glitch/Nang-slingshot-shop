package com.example.demo.api;

import com.example.demo.exception.BusinessException;
import com.example.demo.exception.ConflictException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.exception.AuctionException;
import com.example.demo.exception.AuctionNotActiveException;
import com.example.demo.exception.BidTooLowException;
import com.example.demo.exception.AuctionNotFoundException;
import com.example.demo.exception.UnauthorizedAuctionActionException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.time.Instant;
import java.util.List;

@RestControllerAdvice(basePackages = "com.example.demo.api")
public class ApiExceptionHandler {

    public record FieldErrorResponse(String field, String message) {}

    public record ApiErrorResponse(
            String timestamp,
            int status,
            String error,
            String message,
            List<FieldErrorResponse> errors
    ) {}

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> validation(MethodArgumentNotValidException ex) {
        List<FieldErrorResponse> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldErrorResponse(error.getField(), message(error)))
                .toList();
        return response(HttpStatus.BAD_REQUEST, "Validation failed", errors);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class
    })
    public ResponseEntity<ApiErrorResponse> badRequest(Exception ex) {
        return response(HttpStatus.BAD_REQUEST, "Invalid request", ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> notFound(ResourceNotFoundException ex) {
        return response(HttpStatus.NOT_FOUND, ex.getMessage(), ex.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> conflict(ConflictException ex) {
        return response(HttpStatus.CONFLICT, ex.getMessage(), ex.getMessage());
    }

    @ExceptionHandler(AuctionException.class)
    public ResponseEntity<ApiErrorResponse> auction(AuctionException ex) {
        HttpStatus status = ex instanceof AuctionNotFoundException
                ? HttpStatus.NOT_FOUND
                : ex instanceof UnauthorizedAuctionActionException
                ? HttpStatus.FORBIDDEN
                : ex instanceof AuctionNotActiveException || ex instanceof BidTooLowException
                ? HttpStatus.CONFLICT
                : HttpStatus.BAD_REQUEST;
        return response(status, status.getReasonPhrase(), ex.getMessage());
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiErrorResponse> business(BusinessException ex) {
        return response(HttpStatus.BAD_REQUEST, ex.getMessage(), ex.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> unauthorized(AuthenticationException ex) {
        return response(HttpStatus.UNAUTHORIZED, "Authentication required", "Not logged in");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> forbidden(AccessDeniedException ex) {
        return response(HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission");
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> unexpected(Exception ex, HttpServletRequest request) {
        return response(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred", "Internal server error");
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String error, String message) {
        return response(status, error, message, List.of());
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String error,
                                                       List<FieldErrorResponse> errors) {
        return response(status, error, "Validation failed", errors);
    }

    private ResponseEntity<ApiErrorResponse> response(HttpStatus status, String error,
                                                       String message, List<FieldErrorResponse> errors) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(
                Instant.now().toString(), status.value(), error, message, errors));
    }

    private static String message(FieldError error) {
        return error.getDefaultMessage() == null ? "Invalid value" : error.getDefaultMessage();
    }
}
