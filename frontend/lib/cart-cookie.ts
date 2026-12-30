import "server-only";
import { cookies } from "next/headers";
import { type Cart, parseCart } from "./cart";
import { COOKIE_OPTIONS } from "./config";

const NAME = "shop_cart";
const THIRTY_DAYS = 30 * 24 * 60 * 60;

export async function readCart(): Promise<Cart> {
  return parseCart((await cookies()).get(NAME)?.value);
}

export async function writeCart(cart: Cart): Promise<void> {
  (await cookies()).set(NAME, JSON.stringify(cart), { ...COOKIE_OPTIONS, maxAge: THIRTY_DAYS });
}

export async function clearCart(): Promise<void> {
  (await cookies()).delete(NAME);
}
