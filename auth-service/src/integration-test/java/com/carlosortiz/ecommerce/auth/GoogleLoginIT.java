package com.carlosortiz.ecommerce.auth;

import com.carlosortiz.ecommerce.auth.model.Role;
import com.carlosortiz.ecommerce.auth.model.User;
import com.carlosortiz.ecommerce.auth.repository.UserRepository;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = {"management.tracing.export.otlp.enabled=false", "GOOGLE_CLIENT_ID=our-app",
		"GOOGLE_CLIENT_SECRET=our-secret"})
class GoogleLoginIT {

	private static final RSAKey GOOGLE_KEY = newKey();

	private static final String APP_CALLBACK = "http://localhost:3001/api/auth/callback";

	// The verifier and its challenge come from RFC 7636, appendix B
	private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";

	private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";

	@RegisterExtension
	static WireMockExtension google = WireMockExtension.newInstance()
			.options(wireMockConfig().dynamicPort())
			.build();

	@DynamicPropertySource
	static void properties(DynamicPropertyRegistry registry) {
		registry.add("google-login.token-uri", () -> google.baseUrl() + "/token");
		registry.add("google-login.jwk-set-uri", () -> google.baseUrl() + "/certs");
	}

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private UserRepository users;

	@Autowired
	private JwtDecoder jwtDecoder;

	@Autowired
	private JdbcClient jdbc;

	private final MockHttpSession session = new MockHttpSession();

	@BeforeEach
	void setUp() {
		jdbc.sql("DELETE FROM oauth2_authorization").update();
		users.deleteAll();
		google.stubFor(get("/certs").willReturn(okJson(new JWKSet(GOOGLE_KEY).toString())));
	}

	@Test
	void theLoginPageOffersGoogle() {
		assertThat(mvc.get().uri("/login")).hasStatusOk().bodyText().contains("Sign in with Google");
	}

	@Test
	void theLoginPageExplainsAFailedGoogleLogin() {
		assertThat(mvc.get().uri("/login").queryParam("google", "failed")).bodyText().contains("didn't finish");
		assertThat(mvc.get().uri("/login").queryParam("google", "email-taken")).bodyText()
				.contains("already has an account");
	}

	@Test
	void firstLoginCreatesACustomerWhoGetsAndRefreshesOurTokens() {
		authorize();
		String afterLogin = signIn("google-1", "Ana@Example.com", true).getResponse().getRedirectedUrl();
		assertThat(afterLogin).contains("/oauth2/authorize");

		String code = query(authorize().getResponse().getRedirectedUrl()).getFirst("code");
		String tokens = token("grant_type", "authorization_code", "code", code, "redirect_uri", APP_CALLBACK,
				"code_verifier", VERIFIER);

		User ana = users.findByGoogleId("google-1").orElseThrow();
		assertThat(ana.getEmail()).isEqualTo("ana@example.com");
		Jwt access = jwtDecoder.decode(JsonPath.read(tokens, "$.access_token"));
		assertThat(access.getSubject()).isEqualTo(ana.getId().toString());
		assertThat(access.getClaimAsStringList("roles")).containsExactly("CUSTOMER");

		String renewed = token("grant_type", "refresh_token", "refresh_token",
				JsonPath.read(tokens, "$.refresh_token"));
		assertThat(jwtDecoder.decode(JsonPath.read(renewed, "$.access_token")).getSubject())
				.isEqualTo(ana.getId().toString());
	}

	@Test
	void theSameGoogleAccountIsTheSameUserEvenWithANewEmail() {
		signIn("google-1", "ana@example.com", true);
		signIn("google-1", "new@example.com", true);

		assertThat(users.findAll()).singleElement().extracting(User::getEmail).isEqualTo("ana@example.com");
	}

	@Test
	void anEmailWithAPasswordAccountIsNeverTakenOver() {
		users.saveAndFlush(new User("ana@example.com", "{noop}attacker's password", Role.CUSTOMER));

		assertThat(signIn("google-1", "ana@example.com", true)).hasRedirectedUrl("/login?google=email-taken");

		assertThat(users.findByGoogleId("google-1")).isEmpty();
		assertNotLoggedIn();
	}

	@Test
	void anUnverifiedEmailIsRefused() {
		assertThat(signIn("google-1", "ana@example.com", false)).hasRedirectedUrl("/login?google=failed");

		assertThat(users.count()).isZero();
		assertNotLoggedIn();
	}

	@Test
	void anAnswerNobodyAskedForIsRefused() {
		assertThat(mvc.get().uri("/login/oauth2/code/google?code=stolen&state=invented").session(session))
				.hasRedirectedUrl("/login?google=failed");
		assertNotLoggedIn();
	}

	@Test
	void aGoogleAccountCannotLogInWithAPassword() {
		users.saveAndFlush(User.fromGoogle("google-1", "ana@example.com"));

		for (String password : new String[] {"", "null", "correct horse battery"}) {
			assertThat(mvc.post().uri("/login").session(session).with(csrf())
					.param("username", "ana@example.com").param("password", password))
					.hasRedirectedUrl("/login?error");
		}
	}

	private void assertNotLoggedIn() {
		assertThat(authorize().getResponse().getRedirectedUrl()).endsWith("/login");
	}

	private MvcTestResult signIn(String googleId, String email, boolean verified) {
		String location = mvc.get().uri("/oauth2/authorization/google").session(session).exchange()
				.getResponse().getRedirectedUrl();
		assertThat(location).startsWith("https://accounts.google.com/");
		MultiValueMap<String, String> sent = query(location);
		assertThat(sent.getFirst("redirect_uri")).isEqualTo("http://localhost:8080/login/oauth2/code/google");
		google.stubFor(post("/token").willReturn(okJson("""
				{"access_token": "unused", "token_type": "Bearer", "expires_in": 3600, "id_token": "%s"}
				""".formatted(idToken(googleId, email, verified, sent.getFirst("nonce"))))));

		return mvc.get().uri("/login/oauth2/code/google").session(session)
				.queryParam("code", "from-google").queryParam("state", sent.getFirst("state")).exchange();
	}

	private MvcTestResult authorize() {
		return mvc.get().uri("/oauth2/authorize").session(session).accept(MediaType.TEXT_HTML)
				.queryParam("response_type", "code").queryParam("client_id", "web-app").queryParam("scope", "openid")
				.queryParam("redirect_uri", APP_CALLBACK).queryParam("code_challenge", CHALLENGE)
				.queryParam("code_challenge_method", "S256").exchange();
	}

	private String token(String... parameters) {
		var request = mvc.post().uri("/oauth2/token").with(httpBasic("web-app", "web-app-local-secret"));
		for (int i = 0; i < parameters.length; i += 2) {
			request.param(parameters[i], parameters[i + 1]);
		}
		MvcTestResult result = request.exchange();
		assertThat(result).hasStatusOk();
		return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
	}

	private static MultiValueMap<String, String> query(String url) {
		MultiValueMap<String, String> found = new LinkedMultiValueMap<>();
		UriComponentsBuilder.fromUriString(url).build().getQueryParams().forEach((name, values) -> values
				.forEach(value -> found.add(name, URLDecoder.decode(value, StandardCharsets.UTF_8))));
		return found;
	}

	private static String idToken(String googleId, String email, boolean verified, String nonce) {
		try {
			SignedJWT token = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(GOOGLE_KEY.getKeyID()).build(),
					new JWTClaimsSet.Builder().issuer("https://accounts.google.com").audience("our-app").subject(googleId)
							.claim("email", email).claim("email_verified", verified).claim("nonce", nonce)
							.issueTime(new Date()).expirationTime(Date.from(Instant.now().plusSeconds(3600))).build());
			token.sign(new RSASSASigner(GOOGLE_KEY));
			return token.serialize();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

	private static RSAKey newKey() {
		try {
			return new RSAKeyGenerator(2048).keyID("google-key").generate();
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

}
