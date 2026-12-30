import assert from "node:assert/strict";
import { test } from "node:test";
import { shirtLook } from "./shirt-look.ts";

test("a tee is drawn with a crew neck and short sleeves", () => {
  assert.deepEqual(shirtLook("Classic Crew Tee, Black"), {
    color: "#2b2b2e",
    neck: "crew",
    longSleeves: false,
    pocket: false,
    pattern: "plain",
  });
});

test("the name decides the neck, sleeves and pattern", () => {
  assert.equal(shirtLook("V-Neck Tee, Navy").neck, "v");
  assert.equal(shirtLook("Pique Polo, Green").neck, "polo");
  assert.equal(shirtLook("Oxford Button-Down, Blue").longSleeves, true);
  assert.equal(shirtLook("Long Sleeve Tee, Grey").longSleeves, true);
  assert.equal(shirtLook("Striped Tee, Blue").pattern, "stripes");
  assert.equal(shirtLook("Flannel Shirt, Red Check").pattern, "check");
});

test("a name without a known color still gets a drawing", () => {
  assert.match(shirtLook("Constructor").color, /^#[0-9a-f]{6}$/);
  assert.match(shirtLook("").color, /^#[0-9a-f]{6}$/);
});
