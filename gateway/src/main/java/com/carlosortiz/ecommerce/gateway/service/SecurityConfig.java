package com.carlosortiz.ecommerce.gateway.service;

import com.carlosortiz.ecommerce.gateway.exception.ProblemWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.servlet.JwkSetUriJwtDecoderBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RateLimitProperties.class)
public class SecurityConfig {

	private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

	// List only what is public; everything else must need a token, including routes added later
	@Bean
	SecurityFilterChain gatewaySecurity(HttpSecurity http, ProblemWriter problems, RateLimitProperties limits)
			throws Exception {
		AuthenticationEntryPoint loginRequired = loginRequired(problems);
		return http
				.authorizeHttpRequests(requests -> requests
						.requestMatchers(HttpMethod.GET, "/api/styles/**", "/api/products/**").permitAll()
						.requestMatchers(HttpMethod.POST, "/api/users").permitAll()
						// Keep this to POST on the webhook: only there does payment-service check a signature instead of a token
						.requestMatchers(HttpMethod.POST, "/api/payments/webhook").permitAll()
						.requestMatchers("/login", "/login/oauth2/**", "/oauth2/**", "/.well-known/**", "/userinfo", "/connect/**").permitAll()
						.requestMatchers("/actuator/**", "/error").permitAll()
						.anyRequest().authenticated())
				.oauth2ResourceServer(server -> server
						.jwt(jwt -> { })
						.authenticationEntryPoint(loginRequired)
						.withObjectPostProcessor(new ObjectPostProcessor<BearerTokenAuthenticationFilter>() {
							@Override
							public <T extends BearerTokenAuthenticationFilter> T postProcess(T filter) {
								reportUnreachableAuthService(filter, loginRequired, problems);
								return filter;
							}
						}))
				.exceptionHandling(errors -> errors.authenticationEntryPoint(loginRequired))
				.addFilterAfter(new RateLimitFilter(limits, problems), BearerTokenAuthenticationFilter.class)
				// Safe only while the gateway itself never reads a login from a cookie
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.build();
	}

	@Bean
	JwkSetUriJwtDecoderBuilderCustomizer keyDownloadTimeouts() {
		SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
		requests.setConnectTimeout(Duration.ofSeconds(1));
		requests.setReadTimeout(Duration.ofSeconds(2));
		return builder -> builder.restOperations(new RestTemplate(requests));
	}

	private static AuthenticationEntryPoint loginRequired(ProblemWriter problems) {
		BearerTokenAuthenticationEntryPoint standard = new BearerTokenAuthenticationEntryPoint();
		return (request, response, ex) -> {
			standard.commence(request, response, ex);
			problems.write(response, HttpStatus.UNAUTHORIZED, "A valid access token is required");
		};
	}

	private static void reportUnreachableAuthService(BearerTokenAuthenticationFilter filter,
			AuthenticationEntryPoint loginRequired, ProblemWriter problems) {
		filter.setAuthenticationFailureHandler((request, response, ex) -> {
			if (ex instanceof AuthenticationServiceException) {
				log.warn("Could not get the keys to check a token", ex);
				problems.write(response, HttpStatus.SERVICE_UNAVAILABLE,
						"Logins can't be checked right now; try again later");
				return;
			}
			loginRequired.commence(request, response, ex);
		});
	}

}
