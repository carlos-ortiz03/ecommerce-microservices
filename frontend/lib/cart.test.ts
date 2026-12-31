import assert from "node:assert/strict";
import { test } from "node:test";
import { countItems, emptyCart, MAX_LINES, parseCart, withNewKey, withQuantity } from "./cart.ts";

const MUG = "aa77722e-c94b-41e8-bff9-0813b74390df";

test("a saved cart keeps its key, so a repeated checkout uses the same one", () => {
  const cart = withQuantity(emptyCart(), MUG, 2);
  assert.deepEqual(parseCart(JSON.stringify(cart)), cart);
});

test("every change to the items gives a new key", () => {
  const first = withQuantity(emptyCart(), MUG, 1);
  assert.notEqual(withQuantity(first, MUG, 2).key, first.key);
});

test("a cart remembers its order until its items change", () => {
  const cart = { ...withQuantity(emptyCart(), MUG, 2), orderId: crypto.randomUUID() };
  assert.deepEqual(parseCart(JSON.stringify(cart)), cart);
  assert.equal(withQuantity(cart, MUG, 3).orderId, undefined);
  assert.equal(withNewKey(cart).orderId, undefined);
  assert.equal(parseCart(JSON.stringify({ ...cart, orderId: "../users" })).orderId, undefined);
});

test("a new key keeps the items", () => {
  const cart = withQuantity(emptyCart(), MUG, 2);
  const renewed = withNewKey(cart);
  assert.deepEqual(renewed.items, cart.items);
  assert.notEqual(renewed.key, cart.key);
});

test("quantity 0 removes the product and quantities stop at 100", () => {
  const cart = withQuantity(emptyCart(), MUG, 500);
  assert.equal(countItems(cart), 100);
  assert.deepEqual(withQuantity(cart, MUG, 0).items, {});
});

test("a cookie that isn't a valid cart becomes an empty cart", () => {
  const key = crypto.randomUUID();
  const tooMany = Object.fromEntries(Array.from({ length: MAX_LINES + 1 }, () => [crypto.randomUUID(), 1]));
  const bad = [
    undefined, "", "null", "[]", "{", '{"key":"x","items":{}}',
    JSON.stringify({ key, items: null }),
    JSON.stringify({ key, items: { "../users": 1 } }),
    JSON.stringify({ key, items: { [MUG]: -1 } }),
    JSON.stringify({ key, items: { [MUG]: 1.5 } }),
    JSON.stringify({ key, items: { [MUG]: "1" } }),
    JSON.stringify({ key, items: tooMany }),
  ];
  for (const raw of bad) assert.deepEqual(parseCart(raw).items, {}, String(raw));
});
