import assert from "node:assert/strict";
import { test } from "node:test";
import { testPublishableKey } from "./stripe-key.ts";

test("a publishable test key can be used", () => {
  assert.equal(testPublishableKey("pk_test_example"), "pk_test_example");
});

test("live keys, secret keys and missing keys never reach the browser", () => {
  for (const key of ["pk_live_example", "sk_test_example", "sk_live_example", "whsec_example", "", undefined]) {
    assert.equal(testPublishableKey(key), null);
  }
});
