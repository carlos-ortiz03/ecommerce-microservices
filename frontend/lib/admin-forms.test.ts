import assert from "node:assert/strict";
import { test } from "node:test";
import { parseDetails, parseNewSizes, parseStockChange, parseWholeNumber, textValues } from "./admin-forms.ts";

test("details are trimmed and an empty description is left out", () => {
  assert.deepEqual(parseDetails({ name: " Tee ", description: " ", price: "24.99" }), {
    value: { name: "Tee", description: null, price: 24.99 },
  });
});

test("line breaks in a description are kept", () => {
  const parsed = parseDetails({ name: "Tee", description: "Soft\r\nCotton", price: "1" });
  assert.equal("value" in parsed && parsed.value.description, "Soft\nCotton");
});

test("prices that aren't plain amounts are refused", () => {
  for (const price of ["", "-1", "1.999", "1e3", "abc", "1,50"]) {
    assert.ok("message" in parseDetails({ name: "Tee", price }), price);
  }
});

test("an empty stock field is never read as 0", () => {
  assert.equal(parseWholeNumber("0"), 0);
  for (const stock of [undefined, "", " ", "-1", "1.5", "1e3"]) {
    assert.equal(parseWholeNumber(stock), null);
  }
});

test("a stock change is added or removed by the button that was used", () => {
  assert.deepEqual(parseStockChange("20", "add"), { value: 20 });
  assert.deepEqual(parseStockChange("3", "remove"), { value: -3 });
  for (const amount of [undefined, "", "0", "-5", "1.5", "1000001"]) {
    assert.ok("message" in parseStockChange(amount, "add"), amount);
  }
  assert.ok("message" in parseStockChange("5", undefined));
});

test("only the sizes that were filled in are sent", () => {
  assert.deepEqual(parseNewSizes({ "sku-S": "", "stock-S": "", "sku-M": "tee-m", "stock-M": "5" }), {
    value: [{ sku: "TEE-M", size: "M", stock: 5 }],
  });
});

test("a half-filled size or no size at all is refused", () => {
  assert.ok("message" in parseNewSizes({ "sku-M": "TEE-M", "stock-M": "" }));
  assert.ok("message" in parseNewSizes({ "sku-M": "", "stock-M": "5" }));
  assert.ok("message" in parseNewSizes({}));
});

test("fields that Next.js adds to a form are ignored", () => {
  const form = new FormData();
  form.set("$ACTION_KEY", "x");
  form.set("name", "Tee");
  assert.deepEqual(textValues(form), { name: "Tee" });
});
