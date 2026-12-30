import assert from "node:assert/strict";
import { test } from "node:test";
import { shirtData, toScriptJson } from "./structured-data.ts";

const shirt = { id: "1", name: "Tee", description: null, price: 18, sizes: [{ stock: 0 }, { stock: 2 }] };

test("a shirt is in stock when any size is", () => {
  const { offers } = shirtData(shirt, "https://shop.example");
  assert.equal(offers.availability, "https://schema.org/InStock");
  assert.equal(offers.price, "18.00");
  assert.equal(offers.url, "https://shop.example/shirts/1");
  const soldOut = shirtData({ ...shirt, sizes: [{ stock: 0 }] }, "https://shop.example");
  assert.equal(soldOut.offers.availability, "https://schema.org/OutOfStock");
});

test("a name can't close the script tag", () => {
  const json = toScriptJson({ name: "</script><script>alert(1)</script>" });
  assert.ok(!json.includes("<"));
  assert.equal(JSON.parse(json).name, "</script><script>alert(1)</script>");
});
