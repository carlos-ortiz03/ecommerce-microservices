package com.carlosortiz.ecommerce.catalog.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.sql.SQLException;
import java.util.Map;
import java.util.TreeMap;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private static final String UNIQUE_VIOLATION = "23505";

	@ExceptionHandler({ProductNotFoundException.class, StyleNotFoundException.class, ImageNotFoundException.class})
	ProblemDetail handleNotFound(RuntimeException ex) {
		return problem(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(DuplicateSkuException.class)
	ProblemDetail handleDuplicateSku(DuplicateSkuException ex) {
		return problem(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler(StaleVersionException.class)
	ProblemDetail handleStaleVersion(StaleVersionException ex) {
		return problem(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler(StockChangeReusedException.class)
	ProblemDetail handleStockChangeReused(StockChangeReusedException ex) {
		return problem(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler(InvalidStockChangeException.class)
	ProblemDetail handleInvalidStockChange(InvalidStockChangeException ex) {
		return problem(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
	}

	@ExceptionHandler(InvalidImageException.class)
	ProblemDetail handleInvalidImage(InvalidImageException ex) {
		return problem(ex.getStatus(), ex.getMessage());
	}

	@ExceptionHandler(PropertyReferenceException.class)
	ProblemDetail handleBadSort(PropertyReferenceException ex) {
		return problem(HttpStatus.BAD_REQUEST, "Cannot sort by '" + ex.getPropertyName() + "'");
	}

	@ExceptionHandler(InvalidDataAccessApiUsageException.class)
	ProblemDetail handleBadPaging(InvalidDataAccessApiUsageException ex) {
		log.warn("Rejected query parameters", ex);
		return problem(HttpStatus.BAD_REQUEST, "Invalid paging or sorting parameters");
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail handleConstraintViolation(DataIntegrityViolationException ex) {
		log.warn("Database constraint violated", ex);
		if (UNIQUE_VIOLATION.equals(sqlState(ex))) {
			return problem(HttpStatus.CONFLICT, "The request conflicts with existing data");
		}
		return problem(HttpStatus.BAD_REQUEST, "The request contains data the database rejected");
	}

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
		return problem(HttpStatus.CONFLICT, "The product was modified concurrently; reload and retry");
	}

	@ExceptionHandler(AuthenticationException.class)
	ProblemDetail handleNotLoggedIn(AuthenticationException ex) {
		return problem(HttpStatus.UNAUTHORIZED, "A valid access token is required");
	}

	@ExceptionHandler(AccessDeniedException.class)
	ProblemDetail handleNotAllowed(AccessDeniedException ex) {
		return problem(HttpStatus.FORBIDDEN, "Only an admin can do this");
	}

	@ExceptionHandler(AuthenticationServiceException.class)
	ProblemDetail handleAuthServiceUnavailable(AuthenticationServiceException ex) {
		log.warn("Could not get the keys to check a token", ex);
		return problem(HttpStatus.SERVICE_UNAVAILABLE, "Logins can't be checked right now; try again later");
	}

	// Unexpected errors: log the details, never return them to the client
	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception ex) {
		log.error("Unhandled exception", ex);
		return problem(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		Map<String, String> errors = new TreeMap<>();
		ex.getBindingResult().getFieldErrors()
				.forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

		ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Validation failed");
		body.setProperty("errors", errors);
		return ResponseEntity.badRequest().headers(headers).body(body);
	}

	private static String sqlState(Throwable ex) {
		for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
			if (cause instanceof SQLException sql) {
				return sql.getSQLState();
			}
		}
		return null;
	}

	private static ProblemDetail problem(HttpStatus status, String detail) {
		return ProblemDetail.forStatusAndDetail(status, detail);
	}

}
