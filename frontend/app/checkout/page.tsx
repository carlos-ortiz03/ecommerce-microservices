import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { CheckoutForm } from "@/components/checkout-form";
import { ProblemAlert } from "@/components/problem-alert";
import { ShirtImage } from "@/components/shirt-image";
import { readCart } from "@/lib/cart-cookie";
import { canBeOrdered, cartTotal, loadCartLines } from "@/lib/cart-lines";
import { orderOf } from "@/lib/cart-order";
import { CARD_PAYMENTS, STRIPE_PUBLISHABLE_KEY } from "@/lib/config";
import { describe } from "@/lib/errors";
import { formatMoney, nameWithSize } from "@/lib/format";
import { currentEmail } from "@/lib/session";

export const metadata: Metadata = { title: "Checkout" };

export default async function CheckoutPage() {
  const cart = await readCart();
  if (Object.keys(cart.items).length === 0) redirect("/cart");
  return (
    <>
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">Checkout</h1>
      <CheckoutContent cart={cart} />
    </>
  );
}

async function CheckoutContent({ cart }: { cart: Awaited<ReturnType<typeof readCart>> }) {
  const email = await currentEmail();
  if (!email) return <ProblemAlert problem={{ message: "Log in to order.", loginNeeded: true }} returnTo="/checkout" />;
  const order = await orderOf(cart);
  if (order?.status === "PAID") redirect(`/orders/${order.id}/placed`);
  const lines = await loadCartLines(cart, order?.status === "PENDING").catch(describe);
  if ("message" in lines) return <ProblemAlert problem={lines} returnTo="/checkout" />;
  const total = cartTotal(lines);
  return (
    <div className="grid gap-8 md:grid-cols-[1fr_20rem] md:items-start">
      <section aria-labelledby="payment" className="rounded-xl border p-5">
        <h2 id="payment" className="mb-4 text-xl font-semibold">
          Payment
        </h2>
        {CARD_PAYMENTS && !STRIPE_PUBLISHABLE_KEY ? (
          <ProblemAlert problem={{ message: "Paying isn't possible right now. Try again later." }} />
        ) : (
          <CheckoutForm
            publishableKey={CARD_PAYMENTS ? STRIPE_PUBLISHABLE_KEY : null}
            cartKey={cart.key}
            total={total}
            canBeOrdered={canBeOrdered(lines)}
          />
        )}
      </section>
      <section aria-labelledby="summary" className="rounded-xl border p-5 max-md:order-first">
        <div className="mb-4 flex items-baseline justify-between">
          <h2 id="summary" className="text-xl font-semibold">
            Your order
          </h2>
          <Link href="/cart" className="text-sm underline underline-offset-4">
            Edit cart
          </Link>
        </div>
        <ul className="space-y-3">
          {lines.map(({ productId, quantity, product }) => (
            <li key={productId} className="flex items-center gap-3 text-sm">
              {product && (
                <ShirtImage
                  name={product.name}
                  styleId={product.styleId}
                  imageId={product.imageId}
                  className="size-12 rounded-lg"
                />
              )}
              <span className="flex-1">
                {quantity} × {product ? nameWithSize(product.name, product.size) : "Shirt no longer sold"}
              </span>
              {product && <span>{formatMoney((Math.round(product.price * 100) * quantity) / 100)}</span>}
            </li>
          ))}
        </ul>
        <p className="mt-4 flex justify-between border-t pt-4 font-semibold">
          <span>Total</span>
          <span>{formatMoney(total)}</span>
        </p>
        <p className="mt-2 text-sm text-muted-foreground">Ordering as {email}</p>
      </section>
    </div>
  );
}
