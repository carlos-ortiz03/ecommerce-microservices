// Same limits as order-service's CreateOrderRequest
export const MAX_LINES = 20;
export const MAX_QUANTITY = 100;

const UUID = /^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;

// The key is sent as the Idempotency-Key. It must change with every change to the items and never otherwise,
// so repeating a checkout finds the first order instead of placing another.
// orderId is the order placed with this key. Never copy it to a cart with another key.
export type Cart = { key: string; items: Record<string, number>; orderId?: string };

export function isUuid(value: unknown): value is string {
  return typeof value === "string" && UUID.test(value);
}

export function emptyCart(): Cart {
  return { key: crypto.randomUUID(), items: {} };
}

// The browser can send anything in the cookie: never trust its shape
export function parseCart(raw: string | undefined): Cart {
  try {
    const { key, items, orderId } = JSON.parse(raw ?? "");
    const lines = Object.entries(items);
    const valid =
      isUuid(key) &&
      lines.length <= MAX_LINES &&
      lines.every(([id, quantity]) => isUuid(id) && isQuantity(quantity));
    if (!valid) return emptyCart();
    return { key, items: Object.fromEntries(lines) as Cart["items"], ...(isUuid(orderId) ? { orderId } : {}) };
  } catch {
    return emptyCart();
  }
}

export function withQuantity(cart: Cart, productId: string, quantity: number): Cart {
  const items = { ...cart.items };
  if (quantity <= 0) {
    delete items[productId];
  } else {
    items[productId] = Math.min(quantity, MAX_QUANTITY);
  }
  return { key: crypto.randomUUID(), items };
}

// Use this only when the order placed with the old key is over
export function withNewKey(cart: Cart): Cart {
  return { key: crypto.randomUUID(), items: cart.items };
}

export function countItems(cart: Cart): number {
  return Object.values(cart.items).reduce((sum, quantity) => sum + quantity, 0);
}

function isQuantity(value: unknown): value is number {
  return Number.isInteger(value) && (value as number) >= 1 && (value as number) <= MAX_QUANTITY;
}
