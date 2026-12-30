import assert from "node:assert/strict";
import { test } from "node:test";
import { describe, describeCheckout, describeSave, GatewayError } from "./errors.ts";

test("errors that aren't from the gateway are never swallowed", () => {
  const error = new Error("NEXT_REDIRECT");
  assert.throws(() => describe(error), error);
});

test("a missing login asks for a login", () => {
  assert.equal(describe(new GatewayError(401, "x")).loginNeeded, true);
});

test("the rate limit says how long to wait", () => {
  assert.match(describe(new GatewayError(429, "Too many requests; try again in 7 s")).message, /in 7 s\.$/);
});

test("server errors never show internal details", () => {
  for (const status of [500, 502, 503, 504]) {
    assert.doesNotMatch(describe(new GatewayError(status, "secret detail")).message, /secret/);
  }
});

test("validation errors name the field", () => {
  const error = new GatewayError(400, "Validation failed", { password: "must be at least 12 characters long" });
  assert.equal(describe(error).message, "password must be at least 12 characters long.");
});

test("checkout says when trying again is safe", () => {
  assert.match(describeCheckout(new GatewayError(503, "x")).message, /can't be charged twice/);
  assert.match(describeCheckout(new GatewayError(422, "x")).message, /no longer sold/);
});

test("only an outdated save asks for a reload", () => {
  assert.equal(describeSave(new GatewayError(409, "x")).stale, true);
  assert.equal(describeSave(new GatewayError(400, "x")).stale, undefined);
  assert.equal(describe(new GatewayError(409, "SKU TEE-M already exists")).message, "SKU TEE-M already exists.");
});
