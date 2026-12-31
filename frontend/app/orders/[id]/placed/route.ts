import { type NextRequest, NextResponse } from "next/server";
import { isUuid } from "@/lib/cart";
import { clearCart, readCart } from "@/lib/cart-cookie";
import { APP_URL } from "@/lib/config";

// The browser comes here after paying, and so does the bank's page. Never take this address as proof of a payment
export async function GET(request: NextRequest, { params }: RouteContext<"/orders/[id]/placed">) {
  const { id } = await params;
  if (!isUuid(id)) return new Response(null, { status: 404 });
  if (request.nextUrl.searchParams.get("redirect_status") === "failed") {
    return NextResponse.redirect(new URL(`/orders/${id}`, APP_URL), 303);
  }
  // Only the cart that was ordered: the customer may have started another one
  if ((await readCart()).orderId === id) await clearCart();
  return NextResponse.redirect(new URL(`/orders/${id}?placed=1`, APP_URL), 303);
}
