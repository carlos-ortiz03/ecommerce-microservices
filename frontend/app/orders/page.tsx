import type { Metadata } from "next";
import Link from "next/link";
import { OrderStatusBadge } from "@/components/order-status";
import { Pager } from "@/components/pager";
import { ProblemAlert } from "@/components/problem-alert";
import { describe } from "@/lib/errors";
import { formatMoney, formatTime, nameWithSize } from "@/lib/format";
import { listOrders } from "@/lib/orders";
import { pageNumber } from "@/lib/page";

export const metadata: Metadata = { title: "My orders" };

export default async function OrdersPage({ searchParams }: PageProps<"/orders">) {
  const page = pageNumber((await searchParams).page);
  return (
    <>
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">My orders</h1>
      <OrderList page={page} />
    </>
  );
}

async function OrderList({ page }: { page: number }) {
  const orders = await listOrders(page).catch(describe);
  if ("message" in orders) return <ProblemAlert problem={orders} returnTo="/orders" />;
  if (orders.content.length === 0) return <p className="text-muted-foreground">No orders here yet.</p>;
  return (
    <>
      <ul className="divide-y border-y">
        {orders.content.map((order) => (
          <li key={order.id}>
            <Link href={`/orders/${order.id}`} className="flex flex-wrap items-center gap-x-4 gap-y-1 py-4 hover:bg-muted/50">
              <span className="min-w-40 flex-1">
                <span className="block font-medium">
                  {order.items.map((item) => `${item.quantity} × ${nameWithSize(item.productName, item.size)}`).join(", ")}
                </span>
                <span className="text-sm text-muted-foreground">{formatTime(order.createdAt)}</span>
              </span>
              <span>{formatMoney(order.total)}</span>
              <OrderStatusBadge status={order.status} />
            </Link>
          </li>
        ))}
      </ul>
      <Pager path="/orders" current={page} total={orders.page.totalPages} />
    </>
  );
}
