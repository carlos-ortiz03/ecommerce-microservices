"use client";

import { CheckoutElementsProvider, PaymentElement, useCheckoutElements } from "@stripe/react-stripe-js/checkout";
import type { Appearance, Stripe } from "@stripe/stripe-js";
// Must stay "pure": the normal import contacts Stripe on every page, not only where someone pays
import { loadStripe } from "@stripe/stripe-js/pure";
import { useRouter } from "next/navigation";
import { useEffect, useMemo, useState, useSyncExternalStore } from "react";
import { Alert, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";

type Props = { publishableKey: string; clientSecret: string; email?: string; orderPath: string; amount: string };

let stripe: Promise<Stripe | null> | undefined;

export function CardForm({ publishableKey, clientSecret, email, orderPath, amount }: Props) {
  const dark = useDarkMode();
  useRefreshWhenOrderChanges(orderPath);
  const options = useMemo(
    () => ({ clientSecret, defaultValues: { email }, elementsOptions: { appearance: appearance(dark === true) } }),
    [clientSecret, email, dark],
  );
  if (dark === null) return <Loading />;
  stripe ??= loadStripe(publishableKey, { developerTools: { assistant: { enabled: false } } });
  return (
    <CheckoutElementsProvider stripe={stripe} options={options}>
      <Fields orderPath={orderPath} amount={amount} />
    </CheckoutElementsProvider>
  );
}

function Fields({ orderPath, amount }: { orderPath: string; amount: string }) {
  const result = useCheckoutElements();
  const router = useRouter();
  const [paying, setPaying] = useState(false);
  const [message, setMessage] = useState<string | null>(null);

  if (result.type === "loading") return <Loading />;
  // Stripe also answers with an error when this order was paid a moment ago
  if (result.type === "error") {
    return <Problem message="The card form could not be loaded. If you just paid, your order updates by itself in a moment. If not, reload the page." />;
  }
  const { checkout } = result;

  async function pay(event: React.FormEvent) {
    event.preventDefault();
    if (paying) return;
    setPaying(true);
    setMessage(null);
    try {
      const outcome = await checkout.confirm({ redirect: "if_required" });
      if (outcome.type === "success") {
        // Only changes the wording: the order becomes paid when payment-service has asked Stripe
        router.replace(`${orderPath}?paid=1`);
        return;
      }
      setMessage(outcome.error.message);
    } catch {
      setMessage("Stripe did not answer. Check your connection and try again: you can't be charged twice for this order.");
    }
    setPaying(false);
  }

  return (
    <form onSubmit={pay} className="space-y-5">
      <PaymentElement options={{ layout: "tabs", wallets: { applePay: "never", googlePay: "never", link: "never" } }} />
      {message && <Problem message={message} />}
      <Button type="submit" size="lg" disabled={paying || !checkout.canConfirm} className="w-full">
        {paying ? "Paying…" : `Pay ${amount}`}
      </Button>
      <p className="text-sm text-muted-foreground">Your card details go straight to Stripe. This shop never sees them.</p>
    </form>
  );
}

function Loading() {
  return (
    <p role="status" className="flex min-h-64 items-center justify-center text-sm text-muted-foreground">
      Loading the card form…
    </p>
  );
}

function Problem({ message }: { message: string }) {
  return (
    <Alert variant="destructive">
      <AlertTitle>{message}</AlertTitle>
    </Alert>
  );
}

const DARK = "(prefers-color-scheme: dark)";

const CHECK_EVERY_MS = 10_000;

// The order can expire or be paid in another tab. A check that fails is ignored, so the form stays as it is.
function useRefreshWhenOrderChanges(orderPath: string) {
  const router = useRouter();
  useEffect(() => {
    const timer = setInterval(async () => {
      if (document.hidden) return;
      const response = await fetch(`${orderPath}/status`).catch(() => null);
      const order = response?.ok ? await response.json().catch(() => null) : null;
      if (order && order.status !== "PENDING") router.refresh();
    }, CHECK_EVERY_MS);
    return () => clearInterval(timer);
  }, [orderPath, router]);
}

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
