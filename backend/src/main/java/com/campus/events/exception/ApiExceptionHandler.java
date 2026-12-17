package com.campus.events.exception;

import com.campus.events.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(ResponseStatusException.class)
  ResponseEntity<ApiError> handleResponseStatus(
    ResponseStatusException exception,
    HttpServletRequest request
  ) {
    HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
    String message = exception.getReason() == null ? status.getReasonPhrase() : exception.getReason();
    return response(status, message, request, Map.of());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiError> handleValidation(
    MethodArgumentNotValidException exception,
    HttpServletRequest request
  ) {
    Map<String, String> fieldErrors = new LinkedHashMap<>();
    exception.getBindingResult().getFieldErrors().forEach(error ->
      fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage())
    );
    return response(HttpStatus.BAD_REQUEST, "Request validation failed", request, fieldErrors);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ApiError> handleUnreadableBody(HttpServletRequest request) {
    return response(HttpStatus.BAD_REQUEST, "Request body is missing or malformed", request, Map.of());
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ApiError> handleAccessDenied(HttpServletRequest request) {
    return response(HttpStatus.FORBIDDEN, "You do not have permission to perform this action", request, Map.of());
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<ApiError> handleConflict(HttpServletRequest request) {
    String message = "/api/ticket-orders".equals(request.getRequestURI())
      && "POST".equalsIgnoreCase(request.getMethod())
        ? "Ticket availability changed while creating this reservation. Refresh the event and try again."
        : "The request conflicts with existing data";
    return response(HttpStatus.CONFLICT, message, request, Map.of());
  }

  private ResponseEntity<ApiError> response(
    HttpStatus status,
    String message,
    HttpServletRequest request,
    Map<String, String> fieldErrors
  ) {
    ApiError body = new ApiError(
      Instant.now(),
      status.value(),
      status.getReasonPhrase(),
      message,
      request.getRequestURI(),
      fieldErrors
    );
    return ResponseEntity.status(status).body(body);
  }
}
