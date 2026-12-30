package com.carlosortiz.ecommerce.order.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.MethodParameter;
import org.springframework.dao.OptimisticLockingFailureException;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Map;
import java.util.TreeMap;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(OrderNotFoundException.class)
	ProblemDetail handleNotFound(OrderNotFoundException ex) {
		return problem(HttpStatus.NOT_FOUND, ex.getMessage());
	}

	@ExceptionHandler(QuantityLimitExceededException.class)
	ProblemDetail handleQuantityLimit(QuantityLimitExceededException ex) {
		return problem(HttpStatus.BAD_REQUEST, ex.getMessage());
	}

	@ExceptionHandler(UnknownProductException.class)
	ProblemDetail handleUnknownProduct(UnknownProductException ex) {
		return problem(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
	}

	@ExceptionHandler(IdempotencyKeyReusedException.class)
	ProblemDetail handleReusedIdempotencyKey(IdempotencyKeyReusedException ex) {
		return problem(HttpStatus.UNPROCESSABLE_CONTENT, ex.getMessage());
	}

	@ExceptionHandler(InvalidOrderTransitionException.class)
	ProblemDetail handleInvalidTransition(InvalidOrderTransitionException ex) {
		return problem(HttpStatus.CONFLICT, ex.getMessage());
	}

	@ExceptionHandler(CatalogUnavailableException.class)
	ProblemDetail handleCatalogUnavailable(CatalogUnavailableException ex) {
		log.warn("Catalog call failed", ex);
		return problem(HttpStatus.SERVICE_UNAVAILABLE, "Product details are unavailable right now; try again later");
	}

	@ExceptionHandler(OptimisticLockingFailureException.class)
	ProblemDetail handleOptimisticLock(OptimisticLockingFailureException ex) {
		return problem(HttpStatus.CONFLICT, "The order was modified concurrently; reload and retry");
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

		return validationFailed(errors, headers);
	}

	// Spring throws this instead of MethodArgumentNotValidException once any parameter has its own constraint: keep both
	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		Map<String, String> errors = new TreeMap<>();
		ex.getBeanResults().forEach(result -> result.getFieldErrors()
				.forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage())));
		ex.getValueResults().forEach(result -> result.getResolvableErrors()
				.forEach(error -> errors.putIfAbsent(nameOf(result.getMethodParameter()), error.getDefaultMessage())));
		return validationFailed(errors, headers);
	}

	private static String nameOf(MethodParameter parameter) {
		RequestHeader header = parameter.getParameterAnnotation(RequestHeader.class);
		return header != null ? header.value() : parameter.getParameterName();
	}

	private static ResponseEntity<Object> validationFailed(Map<String, String> errors, HttpHeaders headers) {
		ProblemDetail body = problem(HttpStatus.BAD_REQUEST, "Validation failed");
		body.setProperty("errors", errors);
		return ResponseEntity.badRequest().headers(headers).body(body);
	}

	private static ProblemDetail problem(HttpStatus status, String detail) {
		return ProblemDetail.forStatusAndDetail(status, detail);
	}

}
