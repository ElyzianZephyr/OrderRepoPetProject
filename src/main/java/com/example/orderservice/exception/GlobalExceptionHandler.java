package com.example.orderservice.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.net.URI;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            String message = fieldError.getDefaultMessage() != null
                    ? fieldError.getDefaultMessage()
                    : "invalid value";
            errors.merge(fieldError.getField(), message, (existing, next) -> existing + "; " + next);
        }

        ProblemDetail problem = buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Validation Failed",
                "One or more fields have invalid values",
                request
        );
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        log.debug("Malformed request body on {}: {}", request.getRequestURI(), ex.getMessage());
        return buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Malformed Request",
                "Request body is invalid or contains an unsupported value",
                request
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request
    ) {
        String detail = buildTypeMismatchMessage(ex);
        return buildProblemDetail(
                HttpStatus.BAD_REQUEST,
                "Invalid Parameter",
                detail,
                request
        );
    }

    @ExceptionHandler({CustomerNotFoundException.class, OrderNotFoundException.class})
    public ProblemDetail handleNotFound(
            RuntimeException ex,
            HttpServletRequest request
    ) {
        return buildProblemDetail(
                HttpStatus.NOT_FOUND,
                "Resource Not Found",
                ex.getMessage(),
                request
        );
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ProblemDetail handleDuplicateResource(
            DuplicateResourceException ex,
            HttpServletRequest request
    ) {
        return buildProblemDetail(
                HttpStatus.CONFLICT,
                "Resource Conflict",
                ex.getMessage(),
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(
            DataIntegrityViolationException ex,
            HttpServletRequest request
    ) {
        String rootMessage = ex.getMostSpecificCause().getMessage();
        String detail = "Resource already exists or violates data integrity constraints";

        if (rootMessage != null) {
            if (rootMessage.contains("uq_customers_email")) {
                detail = "Customer with this email already exists";
            } else if (rootMessage.contains("uq_orders_external_id")) {
                detail = "Order with this externalId already exists";
            }
        }

        log.warn("Data integrity violation on {}: {}", request.getRequestURI(), rootMessage);
        return buildProblemDetail(
                HttpStatus.CONFLICT,
                "Resource Conflict",
                detail,
                request
        );
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(
            Exception ex,
            HttpServletRequest request
    ) {
        log.error("Unexpected error while handling {} {}", request.getMethod(), request.getRequestURI(), ex);
        return buildProblemDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal Server Error",
                "An unexpected error occurred",
                request
        );
    }

    private ProblemDetail buildProblemDetail(
            HttpStatus status,
            String title,
            String detail,
            HttpServletRequest request
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        return problem;
    }

    private String buildTypeMismatchMessage(MethodArgumentTypeMismatchException ex) {
        Class<?> requiredType = ex.getRequiredType();
        if (requiredType != null && requiredType.isEnum()) {
            return String.format(
                    "Invalid value '%s' for parameter '%s'. Allowed values: %s",
                    ex.getValue(),
                    ex.getName(),
                    Arrays.toString(requiredType.getEnumConstants())
            );
        }
        String typeName = requiredType != null ? requiredType.getSimpleName() : "required type";
        return String.format(
                "Invalid value '%s' for parameter '%s'. Expected %s",
                ex.getValue(),
                ex.getName(),
                typeName
        );
    }
}
