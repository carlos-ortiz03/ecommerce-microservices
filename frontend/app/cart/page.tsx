import type { Metadata } from "next";
import Link from "next/link";
import { redirect } from "next/navigation";
import { changeQuantity } from "@/app/actions";
import { LoginLink, ProblemAlert } from "@/components/problem-alert";
import { ShirtImage } from "@/components/shirt-image";
import { SubmitButton } from "@/components/submit-button";
import { buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { type Cart, MAX_QUANTITY } from "@/lib/cart";
import { readCart } from "@/lib/cart-cookie";
import { type CartLine as Line, cartTotal, loadCartLines } from "@/lib/cart-lines";
import { orderOf } from "@/lib/cart-order";
import { describe } from "@/lib/errors";
import { formatMoney, nameWithSize } from "@/lib/format";
import { currentEmail } from "@/lib/session";

export const metadata: Metadata = { title: "Cart" };

export default async function CartPage() {
  const cart = await readCart();
  return (
    <>
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">Cart</h1>
      {Object.keys(cart.items).length === 0 ? (
        <p className="text-muted-foreground">
          Your cart is empty.{" "}
          <Link href="/" className="underline underline-offset-4">
            See the shirts
          </Link>
        </p>
      ) : (
        <CartContent cart={cart} />
      )}
    </>
  );
}

async function CartContent({ cart }: { cart: Cart }) {
  const order = await orderOf(cart);
  if (order?.status === "PAID") redirect(`/orders/${order.id}/placed`);
  const lines = await loadCartLines(cart, order?.status === "PENDING").catch(describe);
  if ("message" in lines) return <ProblemAlert problem={lines} returnTo="/cart" />;
  const email = await currentEmail();
  return (
    <>
      <ul className="divide-y border-y">
        {lines.map((line) => (
          <CartLine key={line.productId} {...line} />
        ))}
      </ul>
      <p className="my-6 text-lg font-semibold">Total: {formatMoney(cartTotal(lines))}</p>
      {email ? (
        <Link href="/checkout" className={buttonVariants({ size: "lg" })}>
          Checkout
        </Link>
      ) : (
        <LoginLink returnTo="/checkout" className={buttonVariants({ size: "lg" })}>
          Log in to order
        </LoginLink>
      )}
    </>
  );
}

function CartLine({ productId, quantity, product }: Line) {
  const name = product ? nameWithSize(product.name, product.size) : "Shirt no longer sold";
  return (
    <li className="flex flex-wrap items-center gap-x-4 gap-y-2 py-4">
      {product && (
        <ShirtImage
          name={product.name}
          styleId={product.styleId}
          imageId={product.imageId}
          className="size-16 rounded-lg"
        />
      )}
      <div className="min-w-40 flex-1">
        <p className="font-medium">
          {product ? (
            <Link href={`/shirts/${product.styleId}`} className="underline-offset-4 hover:underline">
              {name}
            </Link>
          ) : (
            name
          )}
        </p>
        {product && <p className="text-sm text-muted-foreground">{formatMoney(product.price)} each</p>}
        {product && product.stock < quantity && (
          <p className="text-sm text-destructive">
            {product.stock === 0 ? "Out of stock" : `Only ${product.stock} in stock`}
          </p>
        )}
      </div>
      {product && (
        <form action={changeQuantity} className="flex items-center gap-2">
          <input type="hidden" name="productId" value={productId} />
          <Input
            key={quantity}
            name="quantity"
            type="number"
            min={1}
            max={MAX_QUANTITY}
            defaultValue={quantity}
            aria-label={`Quantity of ${name}`}
            className="w-20"
            required
          />
          <SubmitButton variant="outline">Update</SubmitButton>
        </form>
      )}
      <form action={changeQuantity}>
        <input type="hidden" name="productId" value={productId} />
        <input type="hidden" name="quantity" value={0} />
        <SubmitButton variant="ghost" aria-label={`Remove ${name}`}>
          Remove
        </SubmitButton>
      </form>
    </li>
  );
}
