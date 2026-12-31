import "server-only";
import { testPublishableKey } from "./stripe-key";

// Never give any of these a NEXT_PUBLIC_ name: Next.js copies those values into the browser's JavaScript
export const GATEWAY_URL = process.env.GATEWAY_URL ?? "http://localhost:8080";

// The addresses the browser uses. Inside Docker, GATEWAY_URL is a different, private one.
export const APP_URL = process.env.APP_URL ?? "http://localhost:3001";
export const AUTH_ISSUER = process.env.AUTH_ISSUER ?? "http://localhost:8080";

export const CLIENT_ID = "web-app";
export const CLIENT_SECRET = process.env.WEB_APP_CLIENT_SECRET ?? "web-app-local-secret";

// The fake provider answers by itself, so checkout asks for a card only with Stripe
export const CARD_PAYMENTS = process.env.PAYMENT_PROVIDER === "stripe";

// Made to be public, unlike the secret key, which only payment-service may have
export const STRIPE_PUBLISHABLE_KEY = testPublishableKey(process.env.STRIPE_PUBLISHABLE_KEY);

// Every cookie must use these: HttpOnly keeps it from page scripts, SameSite from requests sent by other websites
export const COOKIE_OPTIONS = {
  httpOnly: true,
  sameSite: "lax",
  secure: APP_URL.startsWith("https:"),
  path: "/",
} as const;
