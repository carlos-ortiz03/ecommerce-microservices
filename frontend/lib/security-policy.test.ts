import assert from "node:assert/strict";
import { test } from "node:test";
import { securityPolicy } from "./security-policy.ts";

const local = { nonce: "abc", appUrl: "http://localhost:3001", authIssuer: "http://localhost:8080/", development: false };

test("scripts need the nonce, and eval is only for development", () => {
  assert.match(securityPolicy(local), /script-src 'self' 'nonce-abc' 'strict-dynamic';/);
  assert.match(securityPolicy({ ...local, development: true }), /'unsafe-eval'/);
});

test("only Stripe can be shown in a frame", () => {
  const frames = securityPolicy(local).split("; ").find((rule) => rule.startsWith("frame-src"));
  assert.equal(frames, "frame-src https://js.stripe.com https://*.js.stripe.com https://hooks.stripe.com");
});

test("logging out may redirect to auth-service", () => {
  assert.match(securityPolicy(local), /form-action 'self' http:\/\/localhost:8080;/);
});

test("requests are upgraded only when the shop uses HTTPS", () => {
  assert.doesNotMatch(securityPolicy(local), /upgrade-insecure-requests/);
  assert.match(securityPolicy({ ...local, appUrl: "https://shop.example" }), /upgrade-insecure-requests/);
});
