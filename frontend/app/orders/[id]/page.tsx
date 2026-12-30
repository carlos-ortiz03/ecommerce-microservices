import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { AutoRefresh } from "@/components/auto-refresh";
import { GoToPayment } from "@/components/go-to-payment";
import { OrderStatusBadge } from "@/components/order-status";
import { ProblemAlert } from "@/components/problem-alert";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { buttonVariants } from "@/components/ui/button";
import { isUuid } from "@/lib/cart";
import { describe, GatewayError } from "@/lib/errors";
import { formatMoney, formatTime, nameWithSize } from "@/lib/format";
import { getOrder, type Order } from "@/lib/orders";

export const metadata: Metadata = { title: "Order" };

export default async function OrderPage({ params, searchParams }: PageProps<"/orders/[id]">) {
  const { id } = await params;
  // Never read these as proof: anyone can open these addresses
  const { paid, placed } = await searchParams;
  const backFromPaying = paid === "1";
  const justPlaced = placed === "1";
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
      <h1 className="text-3xl font-semibold tracking-tight">Order</h1>
      <p className="mb-6 text-sm text-muted-foreground">
        {order.id}, placed {formatTime(order.createdAt)}
      </p>
      <div aria-live="polite" className="mb-6">
        <Outcome order={order} backFromPaying={backFromPaying} justPlaced={justPlaced} />
      </div>
      {order.status === "PENDING" && <AutoRefresh />}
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

type OutcomeProps = { order: Order; backFromPaying: boolean; justPlaced: boolean };

function Outcome({ order, backFromPaying, justPlaced }: OutcomeProps) {
  if (order.status === "PENDING" && order.paymentUrl && !backFromPaying) {
    return (
      <div className="space-y-4">
        <p className="flex items-center gap-3">
          <OrderStatusBadge status={order.status} />
          {justPlaced ? "Taking you to the payment page." : "Your shirts are reserved. Pay now to keep them."}
        </p>
        {justPlaced && <GoToPayment url={order.paymentUrl} />}
        <a href={order.paymentUrl} className={buttonVariants({ size: "lg" })}>
          Pay {formatMoney(order.total)}
        </a>
      </div>
    );
  }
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
      {order.status === "PENDING" && (backFromPaying ? "Confirming your payment." : "Reserving your shirts.") + " This page updates by itself."}
      {order.status === "PAID" && "Thank you, your order is paid."}
      {order.status === "CANCELLED" && "This order was cancelled."}
    </p>
  );
}
