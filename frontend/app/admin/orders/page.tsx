import type { Metadata } from "next";
import Link from "next/link";
import { AdminNav } from "@/components/admin-nav";
import { OrderStatusBadge } from "@/components/order-status";
import { Pager } from "@/components/pager";
import { ProblemAlert } from "@/components/problem-alert";
import { buttonVariants } from "@/components/ui/button";
import { adminProblem } from "@/lib/admin";
import { describe } from "@/lib/errors";
import { formatMoney, formatTime, nameWithSize } from "@/lib/format";
import { listEveryonesOrders, ORDER_STATUSES, type OrderStatus } from "@/lib/orders";
import { pageNumber } from "@/lib/page";

export const metadata: Metadata = { title: "All orders" };

export default async function AdminOrdersPage({ searchParams }: PageProps<"/admin/orders">) {
  const problem = await adminProblem();
  if (problem) return <ProblemAlert problem={problem} returnTo="/admin/orders" />;
  const query = await searchParams;
  const status = ORDER_STATUSES.find((known) => known === query.status);
  return (
    <>
      <AdminNav />
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">All orders</h1>
      <nav aria-label="Filter by status" className="mb-6 flex flex-wrap gap-2">
        {[undefined, ...ORDER_STATUSES].map((option) => (
          <Link
            key={option ?? "ALL"}
            href={pathFor(option)}
            aria-current={option === status ? "page" : undefined}
            className={buttonVariants({ variant: option === status ? "default" : "outline", size: "sm" })}
          >
            {option ? option[0] + option.slice(1).toLowerCase() : "All"}
          </Link>
        ))}
      </nav>
      <OrderList page={pageNumber(query.page)} status={status} />
    </>
  );
}

function pathFor(status?: OrderStatus): string {
  return status ? `/admin/orders?status=${status}` : "/admin/orders";
}

async function OrderList({ page, status }: { page: number; status?: OrderStatus }) {
  const orders = await listEveryonesOrders(page, status).catch(describe);
  if ("message" in orders) return <ProblemAlert problem={orders} returnTo={pathFor(status)} />;
  if (orders.content.length === 0) return <p className="text-muted-foreground">No orders here.</p>;
  return (
    <>
      <ul className="divide-y border-y">
        {orders.content.map((order) => (
          <li key={order.id} className="flex flex-wrap items-center gap-x-4 gap-y-1 py-4">
            <span className="min-w-40 flex-1">
              <span className="block font-medium">
                {order.items.map((item) => `${item.quantity} × ${nameWithSize(item.productName, item.size)}`).join(", ")}
              </span>
              <span className="block text-sm text-muted-foreground">
                {formatTime(order.createdAt)}, order {order.id}
              </span>
              <span className="block text-sm text-muted-foreground">Customer {order.customerId}</span>
              {order.failureReason && <span className="block text-sm text-destructive">{order.failureReason}</span>}
            </span>
            <span>{formatMoney(order.total)}</span>
            <OrderStatusBadge status={order.status} />
          </li>
        ))}
      </ul>
      <Pager path={pathFor(status)} current={page} total={orders.page.totalPages} />
    </>
  );
}
