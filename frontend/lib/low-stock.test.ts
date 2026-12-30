import assert from "node:assert/strict";
import { test } from "node:test";
import { countSizes, groupByShirt } from "./low-stock.ts";

test("sizes are counted once per shirt", () => {
  const size = (styleId: string, stock: number) => ({ styleId, name: `Shirt ${styleId}`, stock });
  assert.deepEqual(groupByShirt([size("a", 0), size("b", 0), size("a", 0), size("a", 2)]), [
    { styleId: "a", name: "Shirt a", soldOut: 2, low: 1 },
    { styleId: "b", name: "Shirt b", soldOut: 1, low: 0 },
  ]);
  assert.equal(countSizes(1), "1 size");
  assert.equal(countSizes(2), "2 sizes");
});
