import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { AutoRefresh } from "@/components/auto-refresh";
import { CheckoutForm } from "@/components/checkout-form";
import { OrderStatusBadge } from "@/components/order-status";
import { ProblemAlert } from "@/components/problem-alert";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { isUuid } from "@/lib/cart";
import { STRIPE_PUBLISHABLE_KEY } from "@/lib/config";
import { describe, GatewayError } from "@/lib/errors";
import { formatMoney, formatTime, nameWithSize } from "@/lib/format";
import { getOrder, type Order } from "@/lib/orders";

export const metadata: Metadata = { title: "Order" };

export default async function OrderPage({ params, searchParams }: PageProps<"/orders/[id]">) {
  const { id } = await params;
  // Use this only for the wording: anyone can open this address, so it proves nothing about the payment
  const justPlaced = (await searchParams).placed === "1";
  if (!isUuid(id)) notFound();
  const order = await getOrder(id).catch((error) => {
    if (error instanceof GatewayError && error.status === 404) notFound();
    return describe(error);
  });
  if ("message" in order) {
    return (
      <>
        <ProblemAlert problem={order} returnTo={`/orders/${id}`} />
        {!order.loginNeeded && <AutoRefresh />}
      </>
    );
  }
  return (
    <>
      <h1 className="text-3xl font-semibold tracking-tight">
        {justPlaced && (order.status === "PENDING" || order.status === "PAID") ? "Order placed" : "Order"}
      </h1>
      <p className="mb-6 text-sm text-muted-foreground">
        {order.id}, placed {formatTime(order.createdAt)}
      </p>
      <div aria-live="polite" className="mb-6">
        <Outcome order={order} justPlaced={justPlaced} />
      </div>
      {/* Never put AutoRefresh next to the card form: a refresh that fails would remove what the customer typed */}
      {order.status === "PENDING" &&
        (order.paymentClientSecret && !justPlaced ? (
          <Payment order={order} />
        ) : (
          <AutoRefresh />
        ))}
      {order.status === "PENDING" && order.paymentClientSecret && justPlaced && (
        <p className="mb-6 text-sm text-muted-foreground">
          Didn&apos;t finish paying?{" "}
          <Link href={`/orders/${order.id}`} className="underline underline-offset-4">
            Back to the card form
          </Link>
        </p>
      )}
      <ul className="divide-y border-y">
        {order.items.map((item) => (
          <li key={item.productId} className="flex items-center gap-4 py-4">
            <span className="flex-1">
              {item.quantity} × {nameWithSize(item.productName, item.size)}
            </span>
            <span>{formatMoney(item.lineTotal)}</span>
          </li>
        ))}
      </ul>
      <p className="mt-6 text-lg font-semibold">Total: {formatMoney(order.total)}</p>
    </>
  );
}

function Outcome({ order, justPlaced }: { order: Order; justPlaced: boolean }) {
  if (order.status === "FAILED") {
    return (
      <Alert variant="destructive">
        <AlertTitle>{order.failureReason ?? "The order could not be completed"}</AlertTitle>
        <AlertDescription>This order failed and you were not charged.</AlertDescription>
      </Alert>
    );
  }
  return (
    <p className="flex items-center gap-3">
      <OrderStatusBadge status={order.status} />
      {order.status === "PENDING" && describePending(order, justPlaced)}
      {order.status === "PAID" && "Thank you, your order is paid."}
      {order.status === "CANCELLED" && "This order was cancelled."}
    </p>
  );
}

function describePending(order: Order, justPlaced: boolean): string {
  if (justPlaced) return "Thank you. We're confirming your payment, and this page updates by itself.";
  if (order.paymentClientSecret) return "This order isn't paid yet. Your shirts are reserved for 30 minutes after you placed it.";
  return "Reserving your shirts. This page updates by itself.";
}

function Payment({ order }: { order: Order }) {
  if (!STRIPE_PUBLISHABLE_KEY) {
    console.error("STRIPE_PUBLISHABLE_KEY is missing or isn't a test key (pk_test_...), so nobody can pay");
    return <ProblemAlert problem={{ message: "Paying isn't possible right now. Try again later." }} />;
  }
  return (
    <section aria-labelledby="payment" className="mb-8 max-w-xl rounded-xl border p-5">
      <h2 id="payment" className="mb-4 text-xl font-semibold">
        Payment
      </h2>
      <CheckoutForm publishableKey={STRIPE_PUBLISHABLE_KEY} orderId={order.id} total={order.total} />
    </section>
  );
}
