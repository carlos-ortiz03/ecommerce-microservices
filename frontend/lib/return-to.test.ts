import assert from "node:assert/strict";
import { test } from "node:test";
import { safeReturnTo } from "./return-to.ts";

const APP = "http://localhost:3001";

test("paths in this app are kept", () => {
  assert.equal(safeReturnTo("/orders?page=2", APP), "/orders?page=2");
});

test("other websites are refused", () => {
  for (const value of ["/..//evil.example", "/..//localhost:3001//evil.example", "/.//evil.example", null, "", "https://evil.example", "//evil.example", "/\\evil.example", "/\t/evil.example", "javascript:alert(1)"]) {
    const once = safeReturnTo(value, APP);
    assert.equal(once, "/", String(value));
    assert.equal(new URL(safeReturnTo(once, APP), APP).origin, APP);
  }
});
