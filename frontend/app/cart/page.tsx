import type { Metadata } from "next";
import Link from "next/link";
import { changeQuantity } from "@/app/actions";
import { CheckoutForm } from "@/components/checkout-form";
import { LoginLink, ProblemAlert } from "@/components/problem-alert";
import { ShirtPicture } from "@/components/shirt-picture";
import { SubmitButton } from "@/components/submit-button";
import { buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { type Cart, MAX_QUANTITY } from "@/lib/cart";
import { readCart } from "@/lib/cart-cookie";
import { describe, GatewayError } from "@/lib/errors";
import { formatMoney, nameWithSize, totalOf } from "@/lib/format";
import { getProduct, type Product } from "@/lib/products";
import { currentEmail } from "@/lib/session";

export const metadata: Metadata = { title: "Cart" };

type Line = { productId: string; quantity: number; product: Product | null };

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
  const lines = await Promise.all(Object.entries(cart.items).map(loadLine)).catch(describe);
  if ("message" in lines) return <ProblemAlert problem={lines} returnTo="/cart" />;
  const sold = lines.flatMap(({ product, quantity }) => (product ? [{ price: product.price, quantity }] : []));
  const email = await currentEmail();
  return (
    <>
      <ul className="divide-y border-y">
        {lines.map((line) => (
          <CartLine key={line.productId} {...line} />
        ))}
      </ul>
      <p className="my-6 text-lg font-semibold">Total: {formatMoney(totalOf(sold))}</p>
      {email ? (
        <CheckoutForm cartKey={cart.key} />
      ) : (
        <LoginLink returnTo="/cart" className={buttonVariants({ size: "lg" })}>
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
        <div className="flex size-16 items-center justify-center rounded-lg bg-picture">
          <ShirtPicture name={product.name} className="size-14" />
        </div>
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

async function loadLine([productId, quantity]: [string, number]): Promise<Line> {
  try {
    return { productId, quantity, product: await getProduct(productId) };
  } catch (error) {
    if (error instanceof GatewayError && error.status === 404) return { productId, quantity, product: null };
    throw error;
  }
}
