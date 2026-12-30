package com.carlosortiz.ecommerce.auth.service;

import com.carlosortiz.ecommerce.auth.exception.EmailTakenException;
import com.carlosortiz.ecommerce.auth.model.User;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.configurers.oauth2.client.OAuth2LoginConfigurer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@Component
@EnableConfigurationProperties(GoogleLoginProperties.class)
public class GoogleLogin {

	private static final Logger log = LoggerFactory.getLogger(GoogleLogin.class);

	private static final String EMAIL_TAKEN = "email_taken";

	private static final String USER_ID = "user_id";

	private final GoogleLoginProperties google;

	private final UserService users;

	public GoogleLogin(GoogleLoginProperties google, UserService users) {
		this.google = google;
		this.users = users;
	}

	public boolean enabled() {
		return google.enabled();
	}

	void configure(OAuth2LoginConfigurer<?> login) {
		InMemoryClientRegistrationRepository registrations = new InMemoryClientRegistrationRepository(registration());
		DefaultOAuth2AuthorizationRequestResolver requests =
				new DefaultOAuth2AuthorizationRequestResolver(registrations, "/oauth2/authorization");
		requests.setAuthorizationRequestCustomizer(request -> request
				.additionalParameters(parameters -> parameters.put("prompt", "select_account")));
		login.loginPage("/login")
				.clientRegistrationRepository(registrations)
				.authorizedClientRepository(new HttpSessionOAuth2AuthorizedClientRepository())
				.authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(requests))
				.userInfoEndpoint(endpoint -> endpoint.oidcUserService(this::toOurUser))
				.successHandler(new LogInAsOurUser())
				.failureHandler(GoogleLogin::explain);
	}

	private ClientRegistration registration() {
		return ClientRegistration.withRegistrationId("google")
				.clientId(google.clientId())
				.clientSecret(google.clientSecret())
				.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
				.redirectUri(google.redirectUri())
				.scope("openid", "email")
				.issuerUri(google.issuer())
				.authorizationUri(google.authorizationUri())
				.tokenUri(google.tokenUri())
				.jwkSetUri(google.jwkSetUri())
				.build();
	}

	private OidcUser toOurUser(OidcUserRequest request) {
		OidcIdToken token = request.getIdToken();
		if (token.getEmail() == null || !Boolean.TRUE.equals(token.getEmailVerified())) {
			throw new OAuth2AuthenticationException("email_not_verified");
		}
		try {
			User user = users.findOrCreateGoogleUser(token.getSubject(), token.getEmail());
			return new DefaultOidcUser(List.of(), token,
					new OidcUserInfo(Map.of("sub", token.getSubject(), USER_ID, user.getId().toString())), USER_ID);
		}
		catch (EmailTakenException ex) {
			throw new OAuth2AuthenticationException(new OAuth2Error(EMAIL_TAKEN), ex);
		}
	}

	private static void explain(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
			throws IOException {
		boolean emailTaken = ex instanceof OAuth2AuthenticationException oauth
				&& EMAIL_TAKEN.equals(oauth.getError().getErrorCode());
		log.info("Google sign-in failed: {}", ex.getMessage());
		response.sendRedirect(emailTaken ? "/login?google=email-taken" : "/login?google=failed");
	}

	// Keep this: stored logins and tokens expect the same login object whichever way someone logged in.
	// Keep the factor authority too: tokens can't be issued without the login time it holds.
	private static class LogInAsOurUser extends SavedRequestAwareAuthenticationSuccessHandler {

		private final HttpSessionSecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

		@Override
		public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
				Authentication google) throws IOException, ServletException {
			var user = org.springframework.security.core.userdetails.User.withUsername(google.getName())
					.password("").authorities(List.of()).build();
			Authentication ours = UsernamePasswordAuthenticationToken.authenticated(user, null,
					List.of(FactorGrantedAuthority.fromAuthority(FactorGrantedAuthority.AUTHORIZATION_CODE_AUTHORITY)));
			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(ours);
			SecurityContextHolder.setContext(context);
			contexts.saveContext(context, request, response);
			super.onAuthenticationSuccess(request, response, ours);
		}

	}

}
