import assert from "node:assert/strict";
import { test } from "node:test";
import { fitInside } from "./photo.ts";

test("large photos shrink and keep their shape", () => {
  assert.deepEqual(fitInside(4000, 3000, 1200), { width: 1200, height: 900 });
  assert.deepEqual(fitInside(3000, 4000, 1200), { width: 900, height: 1200 });
});

test("small photos are never enlarged, and no side becomes 0", () => {
  assert.deepEqual(fitInside(300, 200, 1200), { width: 300, height: 200 });
  assert.deepEqual(fitInside(10_000, 1, 1200), { width: 1200, height: 1 });
});
