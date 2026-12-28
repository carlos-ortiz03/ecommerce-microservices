package com.carlosortiz.ecommerce.gateway.service;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

// Must stay ahead of Spring's tracing filter, which reads the header this one sets
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

	// Must match management.tracing.baggage.remote-fields in observability.properties
	public static final String HEADER = "correlation-id";

	// Every trace starts here: a client's own trace headers could hide its requests or mix them into another trace
	private static final List<String> CLIENT_TRACE_HEADERS = List.of("traceparent", "tracestate", "baggage", "b3",
			"X-B3-TraceId", "X-B3-SpanId", "X-B3-ParentSpanId", "X-B3-Sampled", "X-B3-Flags");

	private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

	// Client values end up in logs, Kafka headers and the outbox: accept only short, plain IDs
	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String given = request.getHeader(HEADER);
		String id = given != null && VALID.matcher(given).matches() ? given : UUID.randomUUID().toString();

		HttpHeaders headers = new HttpHeaders();
		headers.putAll(new ServletServerHttpRequest(request).getHeaders());
		CLIENT_TRACE_HEADERS.forEach(headers::remove);
		headers.set(HEADER, id);

		response.setHeader(HEADER, id);
		chain.doFilter(new RequestWithHeaders(request, headers), response);
	}

	private static class RequestWithHeaders extends HttpServletRequestWrapper {

		private final HttpHeaders headers;

		RequestWithHeaders(HttpServletRequest request, HttpHeaders headers) {
			super(request);
			this.headers = headers;
		}

		@Override
		public String getHeader(String name) {
			return headers.getFirst(name);
		}

		@Override
		public Enumeration<String> getHeaders(String name) {
			return Collections.enumeration(headers.getOrDefault(name, List.of()));
		}

		@Override
		public Enumeration<String> getHeaderNames() {
			return Collections.enumeration(headers.headerNames());
		}

	}

}
