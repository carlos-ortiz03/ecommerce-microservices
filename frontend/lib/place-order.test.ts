import assert from "node:assert/strict";
import { test } from "node:test";
import { finishOrder, type OrderProgress, type PaymentOutcome } from "./place-order.ts";

const reserving: OrderProgress = { status: "PENDING", paymentClientSecret: null, failureReason: null };
const payable: OrderProgress = { ...reserving, paymentClientSecret: "pi_1_secret_1" };
const paid: OrderProgress = { ...reserving, status: "PAID" };
const failed = (failureReason: string): OrderProgress => ({ ...reserving, status: "FAILED", failureReason });

// Repeats the last answer, like an order that stopped changing
async function run(answers: (OrderProgress | null)[], outcome: PaymentOutcome | null) {
  const secrets: string[] = [];
  const message = await finishOrder({
    confirmPayment: outcome && (async (secret) => (secrets.push(secret), outcome)),
    readOrder: async () => (answers.length > 1 ? answers.shift()! : answers[0]),
    wait: async () => {},
  });
  return { message, secrets };
}

test("waits for the reservation, pays once, then waits until the order is paid", async () => {
  assert.deepEqual(await run([reserving, null, payable, payable, paid], { paid: true }), {
    message: null,
    secrets: ["pi_1_secret_1"],
  });
});

test("a declined card shows the bank's reason", async () => {
  const { message } = await run([payable], { paid: false, message: "Your card has been declined." });
  assert.equal(message, "Your card has been declined.");
});

test("a sold-out shirt is reported without asking for money", async () => {
  assert.deepEqual(await run([reserving, failed("Not enough stock")], { paid: true }), {
    message: "Not enough stock. You were not charged.",
    secrets: [],
  });
});

test("an order that was already paid is never paid again", async () => {
  assert.deepEqual(await run([paid], { paid: true }), { message: null, secrets: [] });
});

test("a late confirmation is left to the order page", async () => {
  assert.equal((await run([payable], { paid: true })).message, null);
});

test("nothing is paid when the reservation never finishes", async () => {
  const { message, secrets } = await run([reserving], { paid: true });
  assert.match(message ?? "", /can't be charged twice/);
  assert.deepEqual(secrets, []);
});

test("an order that ends while the payment is confirmed is not shown as placed", async () => {
  const { message } = await run([payable, failed("The time to pay ran out")], { paid: true });
  assert.equal(message, "The time to pay ran out. You were not charged.");
});

test("an order that needs a card is not shown as placed when checkout asked for none", async () => {
  assert.match((await run([payable], null)).message ?? "", /isn't possible/);
});

test("without card payments the order only has to finish", async () => {
  assert.equal((await run([reserving, paid], null)).message, null);
  assert.equal((await run([failed("Card declined")], null)).message, "Card declined. You were not charged.");
});
