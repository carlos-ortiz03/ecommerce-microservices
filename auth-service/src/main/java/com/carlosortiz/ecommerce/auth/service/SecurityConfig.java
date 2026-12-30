package com.carlosortiz.ecommerce.auth.service;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

@Configuration(proxyBeanMethods = false)
public class SecurityConfig {

	@Bean
	@Order(1)
	SecurityFilterChain oidcEndpoints(HttpSecurity http) throws Exception {
		http.oauth2AuthorizationServer(server -> {
			http.securityMatcher(server.getEndpointsMatcher());
			server.oidc(Customizer.withDefaults());
		});
		return http.authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
				.exceptionHandling(errors -> errors.defaultAuthenticationEntryPointFor(
						new LoginUrlAuthenticationEntryPoint("/login"),
						new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
				.build();
	}

	// CSRF protection may be off only here: these paths never read the login cookie
	@Bean
	@Order(2)
	SecurityFilterChain api(HttpSecurity http) throws Exception {
		return http.securityMatcher("/api/**", "/actuator/**")
				.authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
				.csrf(AbstractHttpConfigurer::disable)
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.build();
	}

	@Bean
	@Order(3)
	SecurityFilterChain loginPage(HttpSecurity http, GoogleLogin google) throws Exception {
		if (google.enabled()) {
			http.oauth2Login(google::configure);
		}
		return http.authorizeHttpRequests(requests -> requests
						// Keep /login here: the form's own permitAll covers it only with ?error or ?logout
						.requestMatchers("/login", "/error").permitAll()
						.anyRequest().authenticated())
				.formLogin(form -> form.loginPage("/login").permitAll())
				.build();
	}

}
