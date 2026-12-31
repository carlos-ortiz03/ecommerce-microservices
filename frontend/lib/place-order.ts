export type OrderProgress = {
  status: "PENDING" | "PAID" | "FAILED" | "CANCELLED";
  paymentClientSecret: string | null;
  failureReason: string | null;
};

export type PaymentOutcome = { paid: true } | { paid: false; message: string };

export type Steps = {
  // Null when nothing needs paying by card, because the fake provider answers by itself
  confirmPayment: ((clientSecret: string) => Promise<PaymentOutcome>) | null;
  readOrder: () => Promise<OrderProgress | null>;
  wait: (ms: number) => Promise<void>;
};

const RESERVING_TRIES = 25;
const CONFIRMING_TRIES = 15;

// Returns the message for the customer, or null when the order is placed.
// Never treat the browser's payment answer as proof: it only means that the order page can take over the waiting
export async function finishOrder({ confirmPayment, readOrder, wait }: Steps): Promise<string | null> {
  const ready = await waitFor((order) => order.paymentClientSecret !== null, RESERVING_TRIES);
  if (!ready) return confirmPayment ? "This takes longer than usual. Try again: you can't be charged twice." : null;
  if (ready.status !== "PENDING") return problemOf(ready);
  // The two sides disagree about the provider: nothing can be paid here
  if (!confirmPayment || !ready.paymentClientSecret) return "Paying isn't possible right now. Try again later.";
  const outcome = await confirmPayment(ready.paymentClientSecret);
  if (!outcome.paid) return outcome.message;
  const settled = await waitFor(() => false, CONFIRMING_TRIES);
  return settled ? problemOf(settled) : null;

  async function waitFor(isReady: (order: OrderProgress) => boolean, tries: number): Promise<OrderProgress | null> {
    for (let i = 0; i < tries; i++) {
      const order = await readOrder();
      if (order && (order.status !== "PENDING" || isReady(order))) return order;
      await wait(i < 4 ? 500 : 1_000);
    }
    return null;
  }
}

function problemOf(order: OrderProgress): string | null {
  if (order.status === "PAID") return null;
  if (order.status === "CANCELLED") return "This order was cancelled.";
  return `${order.failureReason ?? "The order could not be completed"}. You were not charged.`;
}
