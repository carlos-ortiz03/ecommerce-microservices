package com.carlosortiz.ecommerce.catalog.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.servlet.JwkSetUriJwtDecoderBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	// List only what anyone may read; everything else must need an admin, including endpoints added later
	@Bean
	SecurityFilterChain catalogSecurity(HttpSecurity http,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
		AuthenticationEntryPoint rejected = rejected(errors);
		AccessDeniedHandler notAllowed = notAllowed(errors);
		return http
				.authorizeHttpRequests(requests -> requests
						.requestMatchers(HttpMethod.GET, "/api/styles/**", "/api/products/**").permitAll()
						.requestMatchers("/actuator/**", "/error").permitAll()
						.anyRequest().hasRole("ADMIN"))
				.oauth2ResourceServer(server -> server
						.jwt(jwt -> { })
						.authenticationEntryPoint(rejected)
						.accessDeniedHandler(notAllowed)
						.withObjectPostProcessor(new ObjectPostProcessor<BearerTokenAuthenticationFilter>() {
							@Override
							public <T extends BearerTokenAuthenticationFilter> T postProcess(T filter) {
								filter.setAuthenticationFailureHandler(rejected::commence);
								return filter;
							}
						}))
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.build();
	}

	@Bean
	JwkSetUriJwtDecoderBuilderCustomizer keyDownloadTimeouts() {
		SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
		requests.setConnectTimeout(Duration.ofMillis(500));
		requests.setReadTimeout(Duration.ofSeconds(1));
		return builder -> builder.restOperations(new RestTemplate(requests));
	}

	private static AuthenticationEntryPoint rejected(HandlerExceptionResolver errors) {
		BearerTokenAuthenticationEntryPoint standard = new BearerTokenAuthenticationEntryPoint();
		return (request, response, ex) -> {
			if (!(ex instanceof AuthenticationServiceException)) {
				standard.commence(request, response, ex);
			}
			errors.resolveException(request, response, null, ex);
		};
	}

	private static AccessDeniedHandler notAllowed(HandlerExceptionResolver errors) {
		BearerTokenAccessDeniedHandler standard = new BearerTokenAccessDeniedHandler();
		return (request, response, ex) -> {
			standard.handle(request, response, ex);
			errors.resolveException(request, response, null, ex);
		};
	}

}
