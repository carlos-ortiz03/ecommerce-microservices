"use client";

import { Elements, PaymentElement, useElements, useStripe } from "@stripe/react-stripe-js";
import type { Appearance, Stripe } from "@stripe/stripe-js";
// Must stay "pure": the normal import contacts Stripe on every page, not only where someone pays
import { loadStripe } from "@stripe/stripe-js/pure";
import { useRouter } from "next/navigation";
import { useEffect, useMemo, useRef, useState, useSyncExternalStore } from "react";
import { startOrder } from "@/app/actions";
import { ProblemAlert } from "@/components/problem-alert";
import { Button } from "@/components/ui/button";
import type { Problem } from "@/lib/errors";
import { formatMoney } from "@/lib/format";
import { finishOrder, type OrderProgress, type PaymentOutcome } from "@/lib/place-order";

// Give orderId only for an order that already exists and still has to be paid
type Order = { cartKey: string; canBeOrdered: boolean; orderId?: undefined } | { orderId: string };
type Props = Order & { publishableKey: string | null; total: number };

const LOAD_PROBLEM = "The card form could not be loaded. Turn off blockers for this page and reload it.";

let stripeScript: Promise<Stripe | null> | undefined;

export function CheckoutForm({ publishableKey, ...order }: Props) {
  if (publishableKey === null) {
    return (
      <OrderButton {...order} confirmPayment={null}>
        <p className="text-sm text-muted-foreground">Practice payments are on: no card is needed and nothing is charged.</p>
      </OrderButton>
    );
  }
  return <WithStripe publishableKey={publishableKey} order={order} />;
}

function WithStripe({ publishableKey, order }: { publishableKey: string; order: Omit<Props, "publishableKey"> & Order }) {
  const dark = useDarkMode();
  const [blocked, setBlocked] = useState(false);
  // Keep the currency and the card-only setting the same as in payment-service, or Stripe refuses to pay
  const options = useMemo(
    () => ({
      mode: "payment" as const,
      amount: Math.round(order.total * 100),
      currency: "usd",
      allowedPaymentMethodTypes: ["card"],
      appearance: appearance(dark === true),
    }),
    [order.total, dark],
  );
  useEffect(() => {
    stripeScript?.catch(() => {
      // Forget the failed try, so that the next visit loads the script again
      stripeScript = undefined;
      setBlocked(true);
    });
  }, [dark]);
  if (blocked) return <ProblemAlert problem={{ message: LOAD_PROBLEM }} />;
  if (dark === null) return <Loading />;
  stripeScript ??= loadStripe(publishableKey, { developerTools: { assistant: { enabled: false } } });
  return (
    <Elements stripe={stripeScript} options={options}>
      <CardFields order={order} />
    </Elements>
  );
}

function CardFields({ order }: { order: Omit<Props, "publishableKey"> & Order }) {
  const stripe = useStripe();
  const elements = useElements();
  const [state, setState] = useState<"loading" | "ready" | "failed">("loading");

  async function confirmPayment(clientSecret: string, returnUrl: string): Promise<PaymentOutcome> {
    if (!stripe || !elements) return { paid: false, message: "The card form isn't ready yet. Try again." };
    const { error } = await stripe.confirmPayment({
      elements,
      clientSecret,
      redirect: "if_required",
      confirmParams: { return_url: returnUrl },
    });
    // The first answer can get lost: a second try then finds the payment already made
    if (!error || error.payment_intent?.status === "succeeded") return { paid: true };
    return { paid: false, message: error.message ?? "The payment did not work. Try another card." };
  }

  return (
    <OrderButton
      {...order}
      ready={state === "ready" && stripe !== null}
      checkFields={async () => (await elements?.submit())?.error?.message ?? null}
      confirmPayment={confirmPayment}
    >
      {state === "loading" && <Loading />}
      {state === "failed" && <ProblemAlert problem={{ message: LOAD_PROBLEM }} />}
      <PaymentElement
        options={{ layout: "tabs", wallets: { applePay: "never", googlePay: "never", link: "never" } }}
        onReady={() => setState("ready")}
        onLoadError={() => setState("failed")}
      />
      <p className="text-sm text-muted-foreground">Your card details go straight to Stripe. This shop never sees them.</p>
    </OrderButton>
  );
}

type OrderButtonProps = Omit<Props, "publishableKey"> &
  Order & {
    ready?: boolean;
    checkFields?: () => Promise<string | null>;
    confirmPayment: ((clientSecret: string, returnUrl: string) => Promise<PaymentOutcome>) | null;
    children: React.ReactNode;
  };

function OrderButton({ total, ready = true, checkFields, confirmPayment, children, ...order }: OrderButtonProps) {
  const [working, setWorking] = useState(false);
  const [problem, setProblem] = useState<Problem | null>(null);
  // A ref, because state updates too late to stop a second click
  const busy = useRef(false);
  const existing = order.orderId !== undefined;
  useRefreshWhenOrderChanges(order.orderId, busy);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    if (busy.current) return;
    busy.current = true;
    setWorking(true);
    setProblem(null);
    const found = await run().catch(() => ({
      message: "The connection was lost. Try again: you can't be charged twice for this order.",
    }));
    if (!found) return;
    setProblem(found);
    setWorking(false);
    busy.current = false;
  }

  // Returns the problem to show, or null when the browser is on its way to the order page
  async function run(): Promise<Problem | null> {
    // Must stay the first step: Stripe wants its fields checked before anything else happens
    const invalid = await checkFields?.();
    if (invalid) return { message: invalid };
    const started = order.orderId === undefined ? await startOrder(order.cartKey, total) : { orderId: order.orderId };
    if ("problem" in started) return started.problem;
    const orderPath = `/orders/${started.orderId}`;
    const donePath = `${orderPath}/placed`;
    const message = await finishOrder({
      confirmPayment: confirmPayment && ((secret) => confirmPayment(secret, new URL(donePath, location.href).href)),
      readOrder: () => readOrder(orderPath),
      wait: (ms) => new Promise((resolve) => setTimeout(resolve, ms)),
    });
    if (message) return { message };
    location.assign(donePath);
    return null;
  }

  const price = formatMoney(total);
  return (
    <form onSubmit={submit} aria-busy={working} className="space-y-5">
      <p role="status" className="sr-only">
        {working ? "Working on it. This takes a few seconds." : ""}
      </p>
      <div inert={working} className={working ? "space-y-5 opacity-50" : "space-y-5"}>
        {children}
      </div>
      {problem && <ProblemAlert problem={problem} returnTo={existing ? `/orders/${order.orderId}` : "/checkout"} />}
      {!existing && !order.canBeOrdered && (
        <ProblemAlert problem={{ message: "Some shirts in your cart aren't available any more. Edit your cart first." }} />
      )}
      <Button type="submit" size="lg" disabled={working || !ready || (!existing && !order.canBeOrdered)} className="w-full">
        {working ? (existing ? "Paying…" : "Placing your order…") : existing ? `Pay ${price}` : `Place order, ${price}`}
      </Button>
    </form>
  );
}

async function readOrder(orderPath: string): Promise<OrderProgress | null> {
  const response = await fetch(`${orderPath}/status`).catch(() => null);
  return response?.ok ? response.json().catch(() => null) : null;
}

const CHECK_EVERY_MS = 10_000;

// The order can expire or be paid in another tab. A check that fails is ignored, so the form stays as it is.
function useRefreshWhenOrderChanges(orderId: string | undefined, busy: React.RefObject<boolean>) {
  const router = useRouter();
  useEffect(() => {
    if (!orderId) return;
    const timer = setInterval(async () => {
      if (document.hidden || busy.current) return;
      const order = await readOrder(`/orders/${orderId}`);
      if (order && order.status !== "PENDING" && !busy.current) router.refresh();
    }, CHECK_EVERY_MS);
    return () => clearInterval(timer);
  }, [orderId, busy, router]);
}

function Loading() {
  return (
    <p role="status" className="py-8 text-center text-sm text-muted-foreground">
      Loading the card form…
    </p>
  );
}

const DARK = "(prefers-color-scheme: dark)";

// null on the server, which can't know it
function useDarkMode(): boolean | null {
  return useSyncExternalStore<boolean | null>(
    (changed) => {
      const query = window.matchMedia(DARK);
      query.addEventListener("change", changed);
      return () => query.removeEventListener("change", changed);
    },
    () => window.matchMedia(DARK).matches,
    () => null,
  );
}

// Stripe's fields are frames, which can't see this shop's styles: keep these in step with globals.css
function appearance(dark: boolean): Appearance {
  return {
    theme: dark ? "night" : "stripe",
    variables: {
      colorPrimary: dark ? "#e5e5e5" : "#171717",
      colorBackground: dark ? "#171717" : "#ffffff",
      colorText: dark ? "#fafafa" : "#0a0a0a",
      colorDanger: dark ? "#ff6467" : "#e7000b",
      borderRadius: "10px",
      fontFamily: "system-ui, sans-serif",
    },
  };
}
