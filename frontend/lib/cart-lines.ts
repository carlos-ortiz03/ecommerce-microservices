import "server-only";
import type { Cart } from "./cart";
import { GatewayError } from "./errors";
import { totalOf } from "./format";
import { getProduct, type Product } from "./products";

// product is null when the shirt is no longer sold
export type CartLine = { productId: string; quantity: number; product: Product | null };

// Give held when this cart's own unpaid order already holds the shirts: they no longer count as stock
export async function loadCartLines(cart: Cart, held: boolean): Promise<CartLine[]> {
  const lines = await Promise.all(Object.entries(cart.items).map(loadLine));
  if (!held) return lines;
  return lines.map(({ product, quantity, ...line }) => ({
    ...line,
    quantity,
    product: product && { ...product, stock: product.stock + quantity },
  }));
}

export function cartTotal(lines: CartLine[]): number {
  return totalOf(lines.flatMap(({ product, quantity }) => (product ? [{ price: product.price, quantity }] : [])));
}

export function canBeOrdered(lines: CartLine[]): boolean {
  return lines.every(({ product, quantity }) => product !== null && product.stock >= quantity);
}

async function loadLine([productId, quantity]: [string, number]): Promise<CartLine> {
  try {
    return { productId, quantity, product: await getProduct(productId) };
  } catch (error) {
    if (error instanceof GatewayError && error.status === 404) return { productId, quantity, product: null };
    throw error;
  }
}
