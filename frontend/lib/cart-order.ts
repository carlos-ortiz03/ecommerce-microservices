import "server-only";
import type { Cart } from "./cart";
import { GatewayError } from "./errors";
import { cancelOrder, getOrder, type Order } from "./orders";

// The order this cart became, or null when there is none or it can't be read right now
export async function orderOf(cart: Cart): Promise<Order | null> {
  if (!cart.orderId) return null;
  return getOrder(cart.orderId).catch(ignoreGatewayError);
}

// Call this before every change to the items. A paid cart is over, so its shirts must not be bought again;
// an unpaid order would keep its stock and could still be paid next to the new one
export async function isOver(cart: Cart): Promise<boolean> {
  const order = await orderOf(cart);
  if (order?.status === "PENDING") await cancelOrder(order.id).catch(ignoreGatewayError);
  return order?.status === "PAID";
}

function ignoreGatewayError(error: unknown): null {
  if (error instanceof GatewayError) return null;
  throw error;
}
