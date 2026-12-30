"use server";

import { redirect } from "next/navigation";
import { countItems, isUuid, MAX_LINES, withQuantity } from "@/lib/cart";
import { clearCart, readCart, writeCart } from "@/lib/cart-cookie";
import { describe, describeCheckout, type Problem } from "@/lib/errors";
import { gateway } from "@/lib/gateway";
import { type Order, placeOrder } from "@/lib/orders";

// Anyone can call these with any values, like a public API: check every input here

export type AddState = { added?: number; message?: string };

export async function addToCart(state: AddState, form: FormData): Promise<AddState> {
  const productId = form.get("productId");
  if (!isUuid(productId)) return { message: "Unknown shirt." };
  const cart = await readCart();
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
  await writeCart(withQuantity(cart, productId, quantity));
}

export async function checkout(_: Problem | null, form: FormData): Promise<Problem | null> {
  const cart = await readCart();
  if (countItems(cart) === 0) return { message: "Your cart is empty. See My orders for orders you placed." };
  if (form.get("cartKey") !== cart.key) {
    return { message: "Your cart changed in another tab. Reload this page and check it before ordering." };
  }
  let order: Order;
  try {
    order = await placeOrder(cart);
  } catch (error) {
    return describeCheckout(error);
  }
  await clearCart();
  redirect(`/orders/${order.id}?placed=1`);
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
