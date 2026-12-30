import { cookies } from "next/headers";
import { NextResponse } from "next/server";
import { logoutUrl } from "@/lib/auth";
import { clearCart } from "@/lib/cart-cookie";
import { APP_URL } from "@/lib/config";
import { endSession } from "@/lib/session";

// Must stay POST: a link or image on another website can cause a GET, but its POST arrives without our cookie
export async function POST() {
  const tokens = await endSession();
  (await cookies()).delete("shop_session");
  await clearCart();
  return NextResponse.redirect(tokens ? logoutUrl(tokens) : new URL("/", APP_URL), 303);
}
