"use server";

import { countItems, emptyCart, isUuid, MAX_LINES, withNewKey, withQuantity } from "@/lib/cart";
import { clearCart, readCart, writeCart } from "@/lib/cart-cookie";
import { isOver } from "@/lib/cart-order";
import { describe, describeCheckout, type Problem } from "@/lib/errors";
import { gateway } from "@/lib/gateway";
import { cancelOrder, placeOrder } from "@/lib/orders";

// Anyone can call these with any values, like a public API: check every input here

export type AddState = { added?: number; message?: string };

export async function addToCart(state: AddState, form: FormData): Promise<AddState> {
  const productId = form.get("productId");
  if (!isUuid(productId)) return { message: "Unknown shirt." };
  const saved = await readCart();
  const cart = (await isOver(saved)) ? emptyCart() : saved;
  const current = cart.items[productId] ?? 0;
  if (current === 0 && Object.keys(cart.items).length >= MAX_LINES) {
    return { message: `A cart holds up to ${MAX_LINES} different shirts.` };
  }
  await writeCart(withQuantity(cart, productId, current + 1));
  return { added: (state.added ?? 0) + 1 };
}

export async function changeQuantity(form: FormData): Promise<void> {
  const productId = form.get("productId");
  const quantity = Number(form.get("quantity"));
  const cart = await readCart();
  if (!isUuid(productId) || !(productId in cart.items) || !Number.isInteger(quantity)) return;
  if (await isOver(cart)) return clearCart();
  await writeCart(withQuantity(cart, productId, quantity));
}

export type StartedOrder = { orderId: string } | { problem: Problem };

// Calling this again with the same cart finds the same order, so trying again never orders twice
export async function startOrder(cartKey: string, shownTotal: number): Promise<StartedOrder> {
  let cart = await readCart();
  if (countItems(cart) === 0) return { problem: { message: "Your cart is empty. See My orders for orders you placed." } };
  if (cartKey !== cart.key) {
    return { problem: { message: "Your cart changed in another tab. Reload this page and check it before ordering." } };
  }
  try {
    let order = await placeOrder(cart);
    if (order.status === "FAILED" || order.status === "CANCELLED") {
      // An earlier try with this cart is over for good, and its key would find it again every time
      cart = withNewKey(cart);
      await writeCart(cart);
      order = await placeOrder(cart);
    }
    if (order.status === "PENDING" && Math.round(order.total * 100) !== Math.round(shownTotal * 100)) {
      await cancelOrder(order.id);
      await writeCart(withNewKey(cart));
      return { problem: { message: "A price changed while you were here. Check the new total and place the order again. If you had already paid, you get that money back." } };
    }
    await writeCart({ ...cart, orderId: order.id });
    return { orderId: order.id };
  } catch (error) {
    return { problem: describeCheckout(error) };
  }
}

export type SignUpState = { email?: string; created?: boolean; problem?: Problem };

export async function signUp(_: SignUpState, form: FormData): Promise<SignUpState> {
  const email = String(form.get("email") ?? "");
  try {
    await gateway("/api/users", { body: { email, password: String(form.get("password") ?? "") } });
    return { email, created: true };
  } catch (error) {
    return { email, problem: describe(error) };
  }
}
