package com.carlosortiz.ecommerce.auth;

import com.carlosortiz.ecommerce.auth.model.Role;
import com.carlosortiz.ecommerce.auth.model.User;
import com.carlosortiz.ecommerce.auth.repository.UserRepository;
import com.carlosortiz.ecommerce.auth.service.ExpiredLoginCleanup;
import com.carlosortiz.ecommerce.auth.service.SigningKeyStore;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;

@Import(TestcontainersConfiguration.class)
@AutoConfigureMockMvc
@SpringBootTest(properties = "management.tracing.export.otlp.enabled=false")
class LoginFlowIT {

	private static final String PASSWORD = "correct horse battery";

	private static final String REDIRECT_URI = "http://localhost:3001/api/auth/callback";

	private static final String VERIFIER = "a-random-value-only-the-app-knows-0123456789";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private UserRepository users;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JwtDecoder jwtDecoder;

	@Autowired
	private SigningKeyStore signingKeys;

	@Autowired
	private ExpiredLoginCleanup cleanup;

	@Autowired
	private JdbcClient jdbc;

	private User ana;

	@BeforeEach
	void setUp() {
		jdbc.sql("DELETE FROM oauth2_authorization").update();
		users.deleteAll();
		ana = users.saveAndFlush(new User("ana@example.com", passwordEncoder.encode(PASSWORD), Role.CUSTOMER));
	}

	@Test
	void anonymousUserIsSentToTheLoginPage() {
		MvcTestResult result = authorize(new MockHttpSession(), challenge());

		assertThat(result).hasStatus3xxRedirection();
		assertThat(result.getResponse().getRedirectedUrl()).endsWith("/login");
		assertThat(mvc.get().uri("/login")).hasStatusOk().bodyText().contains("name=\"_csrf\"", "type=\"password\"");
	}

	@Test
	void loginGivesTokensForTheRightUser() {
		String tokens = logInAndGetTokens();

		Jwt access = jwtDecoder.decode(JsonPath.read(tokens, "$.access_token"));
		assertThat(access.getSubject()).isEqualTo(ana.getId().toString());
		assertThat(access.getClaimAsString("iss")).isEqualTo("http://localhost:8080");
		assertThat(access.getAudience()).containsExactly("ecommerce-api");
		assertThat(access.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
		assertThat(access.getClaims()).doesNotContainKey("email");

		Jwt id = jwtDecoder.decode(JsonPath.read(tokens, "$.id_token"));
		assertThat(id.getSubject()).isEqualTo(ana.getId().toString());
		assertThat(id.getClaimAsString("email")).isEqualTo("ana@example.com");
		assertThat(id.getClaimAsStringList("roles")).containsExactly("CUSTOMER");
		assertThat(id.getAudience()).containsExactly("web-app");
	}

	@Test
	void googleIsNotOfferedUntilItIsSetUp() {
		assertThat(mvc.get().uri("/login")).hasStatusOk().bodyText().doesNotContain("Google");
	}

	@Test
	void wrongPasswordAndUnknownEmailLookTheSame() {
		for (String email : new String[] {"ana@example.com", "nobody@example.com"}) {
			MvcTestResult result = logIn(new MockHttpSession(), email, "wrong password!");
			assertThat(result.getResponse().getRedirectedUrl()).as(email).isEqualTo("/login?error");
		}
	}

	@Test
	void loginFormNeedsItsCsrfToken() {
		assertThat(mvc.post().uri("/login").param("username", "ana@example.com").param("password", PASSWORD))
				.hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void aStolenCodeIsUselessWithoutTheVerifier() {
		String code = logInAndGetCode();

		assertThat(exchange(code, "a-guess-by-someone-who-stole-the-code-0123456789")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void aCodeWorksOnlyOnce() {
		String code = logInAndGetCode();

		assertThat(exchange(code, VERIFIER)).hasStatusOk();
		assertThat(exchange(code, VERIFIER)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void pkceIsRequired() {
		MockHttpSession session = new MockHttpSession();
		logIn(session, "ana@example.com", PASSWORD);

		assertThat(authorize(session, null).getResponse().getRedirectedUrl()).contains("error=invalid_request");
	}

	@Test
	void codesAreNeverSentToAnUnknownAddress() {
		MockHttpSession session = new MockHttpSession();
		logIn(session, "ana@example.com", PASSWORD);

		assertThat(mvc.get().uri("/oauth2/authorize").session(session).accept(MediaType.TEXT_HTML)
				.queryParam("response_type", "code").queryParam("client_id", "web-app")
				.queryParam("scope", "openid").queryParam("redirect_uri", "https://evil.example")
				.queryParam("code_challenge", challenge()).queryParam("code_challenge_method", "S256"))
				.hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void refreshGivesTheCurrentRoleAndReplacesTheRefreshToken() {
		String first = JsonPath.read(logInAndGetTokens(), "$.refresh_token");
		jdbc.sql("UPDATE users SET role = 'ADMIN'").update();

		MvcTestResult refreshed = refresh(first);

		assertThat(refreshed).hasStatusOk();
		Jwt access = jwtDecoder.decode(JsonPath.read(body(refreshed), "$.access_token"));
		assertThat(access.getClaimAsStringList("roles")).containsExactly("ADMIN");
		Jwt id = jwtDecoder.decode(JsonPath.read(body(refreshed), "$.id_token"));
		assertThat(id.getClaimAsStringList("roles")).containsExactly("ADMIN");
		assertThat(refresh(first)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void aDeletedUserCannotRefresh() {
		String token = JsonPath.read(logInAndGetTokens(), "$.refresh_token");
		users.deleteAll();

		assertThat(refresh(token)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void theSigningKeySurvivesARestartAndItsPrivatePartIsNotPublished() {
		assertThat(signingKeys.loadOrCreate()).isEqualTo(signingKeys.loadOrCreate());

		MvcTestResult keys = mvc.get().uri("/oauth2/jwks").exchange();
		assertThat(keys).hasStatusOk().bodyJson().extractingPath("$.keys[0]").asMap()
				.containsKeys("kid", "n", "e").doesNotContainKeys("d", "p", "q", "dp", "dq", "qi");
	}

	@Test
	void logoutReturnsToTheAppAndEndsTheLogin() {
		MockHttpSession session = new MockHttpSession();
		String idToken = JsonPath.read(body(exchange(logInAndGetCode(session), VERIFIER)), "$.id_token");

		MvcTestResult result = logOut(session, idToken, "http://localhost:3001/");

		assertThat(result).hasStatus3xxRedirection();
		assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("http://localhost:3001/");
		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void logoutNeverReturnsToAnUnknownAddress() {
		MockHttpSession session = new MockHttpSession();
		String idToken = JsonPath.read(body(exchange(logInAndGetCode(session), VERIFIER)), "$.id_token");

		assertThat(logOut(session, idToken, "https://evil.example/")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void cleanupDeletesOnlyExpiredLogins() {
		logInAndGetTokens();
		assertThat(cleanup.deleteExpired()).isZero();

		jdbc.sql("UPDATE oauth2_authorization SET refresh_token_expires_at = now() - interval '1 minute'").update();
		assertThat(cleanup.deleteExpired()).isEqualTo(1);
	}

	private String logInAndGetTokens() {
		MvcTestResult result = exchange(logInAndGetCode(), VERIFIER);
		assertThat(result).hasStatusOk();
		return body(result);
	}

	private MvcTestResult logOut(MockHttpSession session, String idToken, String returnTo) {
		return mvc.get().uri("/connect/logout").session(session).queryParam("id_token_hint", idToken)
				.queryParam("post_logout_redirect_uri", returnTo).exchange();
	}

	private String logInAndGetCode() {
		return logInAndGetCode(new MockHttpSession());
	}

	private String logInAndGetCode(MockHttpSession session) {
		assertThat(logIn(session, "Ana@Example.com", PASSWORD)).hasStatus3xxRedirection();
		String url = authorize(session, challenge()).getResponse().getRedirectedUrl();
		assertThat(url).startsWith(REDIRECT_URI).contains("state=xyz");
		return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("code");
	}

	private MvcTestResult logIn(MockHttpSession session, String email, String password) {
		return mvc.post().uri("/login").session(session).with(csrf())
				.param("username", email).param("password", password).exchange();
	}

	private MvcTestResult authorize(MockHttpSession session, String challenge) {
		var request = mvc.get().uri("/oauth2/authorize").session(session).accept(MediaType.TEXT_HTML)
				.queryParam("response_type", "code").queryParam("client_id", "web-app")
				.queryParam("scope", "openid").queryParam("state", "xyz").queryParam("redirect_uri", REDIRECT_URI);
		if (challenge != null) {
			request.queryParam("code_challenge", challenge).queryParam("code_challenge_method", "S256");
		}
		return request.exchange();
	}

	private MvcTestResult exchange(String code, String verifier) {
		return mvc.post().uri("/oauth2/token").with(httpBasic("web-app", "web-app-local-secret"))
				.param("grant_type", "authorization_code").param("code", code)
				.param("redirect_uri", REDIRECT_URI).param("code_verifier", verifier).exchange();
	}

	private MvcTestResult refresh(String token) {
		return mvc.post().uri("/oauth2/token").with(httpBasic("web-app", "web-app-local-secret"))
				.param("grant_type", "refresh_token").param("refresh_token", token).exchange();
	}

	private static String body(MvcTestResult result) {
		return new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
	}

	private static String challenge() {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
		}
		catch (Exception ex) {
			throw new IllegalStateException(ex);
		}
	}

}
