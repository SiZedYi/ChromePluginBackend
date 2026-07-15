package com.bugblackbox.backend.api;

import com.bugblackbox.backend.service.ApiException;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@ControllerAdvice
public class ApiExceptionHandler {
  @ExceptionHandler(ApiException.class)
  public ResponseEntity<ErrorResponse> handleApiException(ApiException exception) {
    return ResponseEntity
        .status(exception.status())
        .body(new ErrorResponse(exception.error(), exception.getMessage()));
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  public ResponseEntity<ErrorResponse> handleUnsupportedMediaType() {
    return ResponseEntity
        .status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
        .body(new ErrorResponse("UNSUPPORTED_MEDIA_TYPE", "Content-Type must be application/octet-stream."));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ErrorResponse> handleUnreadableBody() {
    return ResponseEntity
        .badRequest()
        .body(new ErrorResponse("INVALID_REQUEST", "Request body could not be read."));
  }

  @ExceptionHandler(IOException.class)
  public ResponseEntity<ErrorResponse> handleIo(IOException exception) {
    return ResponseEntity
        .status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(new ErrorResponse("STORAGE_ERROR", exception.getMessage()));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleUnexpected(Exception exception) {
    return ResponseEntity
        .status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(new ErrorResponse("INTERNAL_ERROR", "Unexpected server error."));
  }

  public record ErrorResponse(String error, String message) {
  }
}
