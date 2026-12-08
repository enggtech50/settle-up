package com.techengg.settleup.observability.utility;

import com.techengg.settleup.common.exception.ApiException;
import com.techengg.settleup.common.exception.ValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.nio.file.AccessDeniedException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Converts every failure into an RFC 9457 problem document with a stable machine-readable {@code code},
 * optional {@code errors} (field validation) and the {@code requestId} for support/log correlation.
 * Internal exception messages are never leaked for 5xx responses.
 */
@RestControllerAdvice
class ApiExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ProblemDetail> handleApi(ApiException ex) {
    ProblemDetail pd = problem(ex.status(), ex.code(), ex.getMessage());
    ex.properties().forEach(pd::setProperty);
    if (ex instanceof ValidationException ve) {
      pd.setProperty("errors", ve.errors());
    }
    ResponseEntity.BodyBuilder builder = ResponseEntity.status(ex.status());
    Object retryAfter = ex.properties().get("retryAfterSeconds");
    if (retryAfter != null) {
      builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
    }
    return builder.body(pd);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ProblemDetail> handleInvalid(MethodArgumentNotValidException ex) {
    List<ValidationException.FieldError> errors = new ArrayList<>();
    ex.getBindingResult().getFieldErrors().forEach(fe ->
      errors.add(new ValidationException.FieldError(fe.getField(), fe.getDefaultMessage())));
    ex.getBindingResult().getGlobalErrors().forEach(ge ->
      errors.add(new ValidationException.FieldError(ge.getObjectName(), ge.getDefaultMessage())));
    return handleApi(new ValidationException(errors));
  }

  @ExceptionHandler(HandlerMethodValidationException.class)
  ResponseEntity<ProblemDetail> handleMethodValidation(HandlerMethodValidationException ex) {
    List<ValidationException.FieldError> errors = new ArrayList<>();
    ex.getParameterValidationResults().forEach(r -> r.getResolvableErrors().forEach(e ->
      errors.add(new ValidationException.FieldError(r.getMethodParameter().getParameterName(),
        e.getDefaultMessage()))));
    return handleApi(new ValidationException(errors));
  }

  @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
    MissingServletRequestParameterException.class})
  ResponseEntity<ProblemDetail> handleUnreadable(Exception ex) {
    return ResponseEntity.badRequest().body(problem(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST",
      "The request could not be read. Check the field types and required parameters."));
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  ResponseEntity<ProblemDetail> handleOptimistic(OptimisticLockingFailureException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(HttpStatus.CONFLICT, "VERSION_CONFLICT",
      "This record was changed by someone else. Reload and try again."));
  }

  /** Concurrent MongoDB transactions touching the same document: one aborts with a write conflict. */
  @ExceptionHandler({org.springframework.dao.TransientDataAccessException.class,
    org.springframework.data.mongodb.UncategorizedMongoDbException.class,
    org.springframework.data.mongodb.MongoTransactionException.class,
    org.springframework.dao.DataIntegrityViolationException.class})
  ResponseEntity<ProblemDetail> handleConcurrent(org.springframework.dao.DataAccessException ex) {
    String text = String.valueOf(ex.getMessage());
    if (ex instanceof org.springframework.dao.TransientDataAccessException || text.contains("WriteConflict")
      || text.contains("TransientTransactionError")) {
      return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(HttpStatus.CONFLICT,
        "CONCURRENT_MODIFICATION", "Someone else changed this at the same moment. Reload and try again."));
    }
    return handleUnexpected(ex);
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<ProblemDetail> handleDuplicate(DuplicateKeyException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(problem(HttpStatus.CONFLICT, "DUPLICATE",
      "A record with the same unique value already exists."));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ResponseEntity<ProblemDetail> handleUpload(MaxUploadSizeExceededException ex) {
    return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(problem(HttpStatus.CONTENT_TOO_LARGE,
      "FILE_TOO_LARGE", "The uploaded file is too large."));
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ProblemDetail> handleDenied(AccessDeniedException ex) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem(HttpStatus.FORBIDDEN, "FORBIDDEN",
      "You do not have permission to perform this action."));
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ProblemDetail> handleAuth(AuthenticationException ex) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem(HttpStatus.UNAUTHORIZED,
      "UNAUTHENTICATED", "Sign in to continue."));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ProblemDetail> handleNoResource(NoResourceFoundException ex) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem(HttpStatus.NOT_FOUND, "NOT_FOUND",
      "Not found"));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
    log.error("Unhandled error", ex);
    return ResponseEntity.internalServerError().body(problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
      "Something went wrong on our side. Please retry; if it keeps failing, contact support with the request id."));
  }

  static ProblemDetail problem(HttpStatus status, String code, String message) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, message);
    pd.setTitle(status.getReasonPhrase());
    pd.setType(URI.create("https://settleup.app/problems/" + code.toLowerCase().replace('_', '-')));
    pd.setProperty("code", code);
    String requestId = MDC.get("requestId");
    if (requestId != null) {
      pd.setProperty("requestId", requestId);
    }
    return pd;
  }

  static Map<String, Object> asMap(ProblemDetail pd) {
    return pd.getProperties() == null ? Map.of() : pd.getProperties();
  }
}
