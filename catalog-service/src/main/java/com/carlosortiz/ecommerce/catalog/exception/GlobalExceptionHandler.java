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
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.sql.SQLException;
import java.util.Map;
import java.util.TreeMap;

/**
 * Turns exceptions into RFC 7807 ProblemDetail responses (application/problem+json).
 * The parent class already covers Spring's own errors, such as malformed JSON or unknown routes.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	// Postgres SQLSTATE for unique_violation
	private static final String UNIQUE_VIOLATION = "23505";

	@ExceptionHandler(ProductNotFoundException.class)
	ProblemDetail handleNotFound(ProductNotFoundException ex) {
		return problem(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(DuplicateSkuException.class)
	ProblemDetail handleDuplicateSku(DuplicateSkuException ex) {
		return problem(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler(StaleProductVersionException.class)
	ProblemDetail handleStaleVersion(StaleProductVersionException ex) {
		return problem(HttpStatus.CONFLICT, ex.getMessage());
	}

	// Unknown sort field, e.g. ?sort=nope
	@ExceptionHandler(PropertyReferenceException.class)
	ProblemDetail handleBadSort(PropertyReferenceException ex) {
		return problem(HttpStatus.BAD_REQUEST, "Cannot sort by '" + ex.getPropertyName() + "'");
	}

	// Paging values Spring Data can't turn into a query, e.g. a page number so large the offset overflows
	@ExceptionHandler(InvalidDataAccessApiUsageException.class)
	ProblemDetail handleBadPaging(InvalidDataAccessApiUsageException ex) {
		log.warn("Rejected query parameters", ex);
		return problem(HttpStatus.BAD_REQUEST, "Invalid paging or sorting parameters");
	}

	// A UNIQUE violation means two requests passed the duplicate check at the same time (409).
	// Any other constraint failure is bad input that validation didn't catch (400).
	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail handleConstraintViolation(DataIntegrityViolationException ex) {
		log.warn("Database constraint violated", ex);
		if (UNIQUE_VIOLATION.equals(sqlState(ex))) {
			return problem(HttpStatus.CONFLICT, "The request conflicts with existing data");
		}
		return problem(HttpStatus.BAD_REQUEST, "The request contains data the database rejected");
	}

	// Someone else changed the same product between our read and our write (@Version mismatch)
	@ExceptionHandler(OptimisticLockingFailureException.class)
	ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
		return problem(HttpStatus.CONFLICT, "The product was modified concurrently; reload and retry");
	}

	// Anything unexpected: log the details, but don't leak stack traces or SQL to the client
	@ExceptionHandler(Exception.class)
	ProblemDetail handleUnexpected(Exception ex) {
		log.error("Unhandled exception", ex);
		return problem(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
	}

	// Adds a field -> message map so clients know exactly which inputs were rejected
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
