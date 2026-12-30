import Link from "next/link";
import { countItems } from "@/lib/cart";
import { readCart } from "@/lib/cart-cookie";
import { currentEmail, currentlyAdmin } from "@/lib/session";
import { LoginLink } from "./problem-alert";
import { Button } from "./ui/button";

export async function SiteHeader() {
  const [email, admin, cart] = await Promise.all([currentEmail(), currentlyAdmin(), readCart()]);
  const link = "hover:underline underline-offset-4";
  return (
    <header className="border-b">
      <nav aria-label="Main" className="mx-auto flex max-w-5xl flex-wrap items-center gap-x-6 gap-y-2 px-5 py-3 text-sm">
        <Link href="/" className="text-base font-semibold">
          Shirt Shop
        </Link>
        <Link href="/orders" className={link}>
          My orders
        </Link>
        <Link href="/cart" className={link}>
          Cart ({countItems(cart)})
        </Link>
        {admin && (
          <Link href="/admin" className={link}>
            Admin
          </Link>
        )}
        <div className="ml-auto flex items-center gap-4">
          {email ? (
            <>
              <span className="text-muted-foreground">{email}</span>
              <form action="/api/auth/logout" method="post">
                <Button type="submit" variant="outline" size="sm">
                  Log out
                </Button>
              </form>
            </>
          ) : (
            <>
              <Link href="/sign-up" className={link}>
                Sign up
              </Link>
              <LoginLink className={link}>Log in</LoginLink>
            </>
          )}
        </div>
      </nav>
    </header>
  );
}
