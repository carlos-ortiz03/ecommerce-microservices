import "server-only";
import * as oidc from "openid-client";
import { APP_URL, AUTH_ISSUER, CLIENT_ID, CLIENT_SECRET, GATEWAY_URL } from "./config";
import { visitorHeaders } from "./visitor";

export type Tokens = { accessToken: string; refreshToken: string; idToken: string; email: string; admin: boolean; expiresAt: number };

export type PendingLogin = { state: string; nonce: string; verifier: string; returnTo: string };

const CALLBACK_URL = `${APP_URL}/api/auth/callback`;

const config = new oidc.Configuration(
  {
    issuer: AUTH_ISSUER,
    // The browser opens these two, so they need the public address; this server calls the other two
    authorization_endpoint: `${AUTH_ISSUER}/oauth2/authorize`,
    end_session_endpoint: `${AUTH_ISSUER}/connect/logout`,
    token_endpoint: `${GATEWAY_URL}/oauth2/token`,
    jwks_uri: `${GATEWAY_URL}/oauth2/jwks`,
  },
  CLIENT_ID,
  undefined,
  oidc.ClientSecretBasic(CLIENT_SECRET),
);
config.timeout = 12;
config[oidc.customFetch] = async (url, options) =>
  fetch(url, { ...options, headers: { ...options.headers, ...(await visitorHeaders()) } } as RequestInit);
oidc.enableNonRepudiationChecks(config);
if (GATEWAY_URL.startsWith("http:")) oidc.allowInsecureRequests(config);

export async function startLogin(returnTo: string): Promise<{ url: URL; pending: PendingLogin }> {
  const pending = {
    state: oidc.randomState(),
    nonce: oidc.randomNonce(),
    verifier: oidc.randomPKCECodeVerifier(),
    returnTo,
  };
  const url = oidc.buildAuthorizationUrl(config, {
    redirect_uri: CALLBACK_URL,
    scope: "openid",
    state: pending.state,
    nonce: pending.nonce,
    code_challenge: await oidc.calculatePKCECodeChallenge(pending.verifier),
    code_challenge_method: "S256",
  });
  return { url, pending };
}

export async function finishLogin(query: string, pending: PendingLogin): Promise<Tokens> {
  const response = await oidc.authorizationCodeGrant(config, new URL(CALLBACK_URL + query), {
    expectedState: pending.state,
    expectedNonce: pending.nonce,
    pkceCodeVerifier: pending.verifier,
    idTokenExpected: true,
  });
  return toTokens(response);
}

// Gives null when auth-service refuses the login for good; throws when it only can't answer now
export async function refresh(tokens: Tokens): Promise<Tokens | null> {
  try {
    return toTokens(await oidc.refreshTokenGrant(config, tokens.refreshToken));
  } catch (error) {
    if (error instanceof oidc.ResponseBodyError && error.error === "invalid_grant") return null;
    throw error;
  }
}

export function logoutUrl(tokens: Tokens): URL {
  return oidc.buildEndSessionUrl(config, {
    id_token_hint: tokens.idToken,
    post_logout_redirect_uri: `${APP_URL}/`,
  });
}

function toTokens(response: oidc.TokenEndpointResponse & oidc.TokenEndpointResponseHelpers): Tokens {
  const claims = response.claims();
  const email = claims?.email;
  if (!response.refresh_token || !response.id_token || typeof email !== "string") {
    throw new Error("auth-service left out a token this app needs");
  }
  return {
    accessToken: response.access_token,
    refreshToken: response.refresh_token,
    idToken: response.id_token,
    email,
    admin: Array.isArray(claims?.roles) && claims.roles.includes("ADMIN"),
    expiresAt: Date.now() + (response.expires_in ?? 0) * 1000,
  };
}
