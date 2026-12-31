import assert from "node:assert/strict";
import { test } from "node:test";
import { GatewayError } from "./errors.ts";
import { orOwnRead } from "./own-read.ts";

const unexpected = () => Promise.reject(new Error("should not be read again"));

test("a shared answer is used as it is", async () => {
  assert.equal(await orOwnRead(Promise.resolve("shared"), unexpected), "shared");
});

test("another visitor's rate limit leads to an own read", async () => {
  const limited = Promise.reject(new GatewayError(429, "Too many requests"));
  assert.equal(await orOwnRead(limited, async () => "own"), "own");
});

test("other errors are passed on", async () => {
  await assert.rejects(orOwnRead(Promise.reject(new GatewayError(503, "Down")), unexpected), { status: 503 });
});
