package com.carlosortiz.ecommerce.gateway.service;

import com.carlosortiz.ecommerce.gateway.exception.ProblemWriter;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

// Never make this a bean: Spring would also run it outside the security chain, before the user is known
class RateLimitFilter extends OncePerRequestFilter {

	// Never compare the raw path here: "/%6Cogin" reaches the login too
	private static final RequestMatcher CREDENTIALS = new OrRequestMatcher(
			PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/login"),
			PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/users"));

	private final RateLimitProperties limits;

	private final ProblemWriter problems;

	// Counts live in this instance's memory: running several gateways needs a shared store such as Redis
	private final Cache<String, Bucket> buckets = Caffeine.newBuilder()
			.expireAfterAccess(Duration.ofMinutes(2)).maximumSize(100_000).build();

	RateLimitFilter(RateLimitProperties limits, ProblemWriter problems) {
		this.limits = limits;
		this.problems = problems;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return request.getRequestURI().startsWith("/actuator");
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		ConsumptionProbe probe = bucketFor(request).tryConsumeAndReturnRemaining(1);
		if (probe.isConsumed()) {
			chain.doFilter(request, response);
			return;
		}
		long seconds = Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds() + 1;
		response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(seconds));
		problems.write(response, HttpStatus.TOO_MANY_REQUESTS, "Too many requests; try again in " + seconds + " s");
	}

	private Bucket bucketFor(HttpServletRequest request) {
		// Never read X-Forwarded-For here: Tomcat does, and only from the proxies in server.tomcat.remoteip.internal-proxies
		String ip = request.getRemoteAddr();
		if (CREDENTIALS.matches(request)) {
			return bucket("credentials:" + ip, limits.credentialAttemptsPerMinute());
		}
		Authentication user = SecurityContextHolder.getContext().getAuthentication();
		String caller = user instanceof JwtAuthenticationToken ? "user:" + user.getName() : "ip:" + ip;
		return bucket(caller, limits.requestsPerMinute());
	}

	private Bucket bucket(String key, int perMinute) {
		return buckets.get(key, ignored -> Bucket.builder()
				.addLimit(limit -> limit.capacity(perMinute).refillGreedy(perMinute, Duration.ofMinutes(1)))
				.build());
	}

}
