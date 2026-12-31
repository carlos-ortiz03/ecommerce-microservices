import "server-only";
import type { Cart } from "./cart";
import { gateway } from "./gateway";
import type { Page } from "./page";

export const ORDER_STATUSES = ["PENDING", "PAID", "FAILED", "CANCELLED"] as const;

export type OrderStatus = (typeof ORDER_STATUSES)[number];

export type Order = {
  id: string;
  status: OrderStatus;
  failureReason: string | null;
  // Opens the card form of this order: only give it to the page of the customer who placed it
  paymentClientSecret: string | null;
  items: { productId: string; sku: string; productName: string; size: string | null; unitPrice: number; quantity: number; lineTotal: number }[];
  total: number;
  createdAt: string;
};

export function placeOrder(cart: Cart): Promise<Order> {
  return gateway("/api/orders", {
    login: "required",
    headers: { "Idempotency-Key": cart.key },
    body: { items: Object.entries(cart.items).map(([productId, quantity]) => ({ productId, quantity })) },
  });
}

export function cancelOrder(id: string): Promise<Order> {
  return gateway(`/api/orders/${id}/cancel`, { method: "POST", login: "required" });
}

export function listOrders(page: number): Promise<Page<Order>> {
  return gateway(`/api/orders?size=20&page=${page - 1}`, { login: "required" });
}

export type AdminOrder = Order & { customerId: string };

export function listEveryonesOrders(page: number, status?: OrderStatus): Promise<Page<AdminOrder>> {
  const filter = status ? `&status=${status}` : "";
  return gateway(`/api/admin/orders?size=20&page=${page - 1}${filter}`, { login: "required" });
}

export function getOrder(id: string): Promise<Order> {
  return gateway(`/api/orders/${id}`, { login: "required" });
}
