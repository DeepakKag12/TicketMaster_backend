package com.showpass.interfaces.rest.advice;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.RateLimitExceededException;
import com.showpass.domain.exception.SeatTakenException;
import com.showpass.domain.port.Clock;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Global REST exception translator returning RFC 7807 ProblemDetail with stable error codes. */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  private final Clock clock;

  public GlobalExceptionHandler(Clock clock) {
    this.clock = clock;
  }

  @ExceptionHandler(DomainException.class)
  public ResponseEntity<ProblemDetail> handleDomainException(
      DomainException ex, HttpServletRequest request) {
    ErrorCode code = ex.errorCode();
    ProblemDetail problem = buildProblem(code, ex.getMessage(), request.getRequestURI());
    ResponseEntity.BodyBuilder builder = ResponseEntity.status(code.httpStatus());
    if (ex instanceof RateLimitExceededException rateLimited) {
      builder.header(
          HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1L, rateLimited.retryAfterSeconds())));
    } else if (ex instanceof SeatTakenException seatTaken) {
      problem.setProperty("unavailableSeatIds", seatTaken.unavailableSeatIds());
      problem.setProperty("suggestedAlternatives", seatTaken.suggestedAlternatives());
    }
    return builder.body(problem);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ProblemDetail> handleValidation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    Map<String, String> fieldErrors = new LinkedHashMap<>();
    for (FieldError error : ex.getBindingResult().getFieldErrors()) {
      fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
    }
    ProblemDetail problem =
        buildProblem(
            ErrorCode.VALIDATION_ERROR,
            "One or more request fields failed validation.",
            request.getRequestURI());
    problem.setProperty("fieldErrors", fieldErrors);
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
  }

  @ExceptionHandler(ConstraintViolationException.class)
  public ResponseEntity<ProblemDetail> handleConstraintViolation(
      ConstraintViolationException ex, HttpServletRequest request) {
    Map<String, String> violations = new LinkedHashMap<>();
    ex.getConstraintViolations()
        .forEach(v -> violations.put(v.getPropertyPath().toString(), v.getMessage()));
    ProblemDetail problem =
        buildProblem(
            ErrorCode.VALIDATION_ERROR,
            "One or more request parameters failed validation.",
            request.getRequestURI());
    problem.setProperty("fieldErrors", violations);
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(problem);
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class,
    MissingRequestHeaderException.class
  })
  public ResponseEntity<ProblemDetail> handleMalformed(Exception ex, HttpServletRequest request) {
    ErrorCode code =
        (ex instanceof MissingRequestHeaderException missing
                && "Idempotency-Key".equalsIgnoreCase(missing.getHeaderName()))
            ? ErrorCode.IDEMPOTENCY_KEY_REQUIRED
            : ErrorCode.MALFORMED_REQUEST;
    ProblemDetail problem = buildProblem(code, ex.getMessage(), request.getRequestURI());
    return ResponseEntity.status(code.httpStatus()).body(problem);
  }

  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<ProblemDetail> handleUnauthorized(
      AuthenticationException ex, HttpServletRequest request) {
    ProblemDetail problem =
        buildProblem(
            ErrorCode.UNAUTHORIZED,
            "Authentication is required to access this resource.",
            request.getRequestURI());
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ProblemDetail> handleAccessDenied(
      AccessDeniedException ex, HttpServletRequest request) {
    ProblemDetail problem =
        buildProblem(
            ErrorCode.FORBIDDEN,
            "You do not have permission to access this resource.",
            request.getRequestURI());
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ProblemDetail> handleNotFound(
      NoResourceFoundException ex, HttpServletRequest request) {
    ProblemDetail problem =
        buildProblem(
            ErrorCode.RESOURCE_NOT_FOUND,
            "Endpoint not found: " + request.getRequestURI(),
            request.getRequestURI());
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
    log.error("Unhandled exception at {}", request.getRequestURI(), ex);
    ProblemDetail problem =
        buildProblem(
            ErrorCode.INTERNAL_ERROR,
            "An unexpected error occurred. Please reference X-Request-Id when reporting.",
            request.getRequestURI());
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problem);
  }

  private ProblemDetail buildProblem(ErrorCode code, String detail, String path) {
    ProblemDetail problem =
        ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(code.httpStatus()), detail);
    problem.setType(URI.create("https://showpass.dev/errors/" + code.name().toLowerCase()));
    problem.setTitle(code.defaultTitle());
    problem.setInstance(URI.create(path));
    problem.setProperty("errorCode", code.name());
    problem.setProperty("timestamp", clock.now().toString());
    String requestId = MDC.get("requestId");
    if (requestId != null) {
      problem.setProperty("requestId", requestId);
    }
    return problem;
  }
}
