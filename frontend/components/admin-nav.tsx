import Link from "next/link";

export function AdminNav() {
  const link = "underline-offset-4 hover:underline";
  return (
    <nav aria-label="Admin" className="mb-6 flex gap-6 text-sm">
      <Link href="/admin" className={link}>
        Shirts
      </Link>
      <Link href="/admin/styles/new" className={link}>
        Add a shirt
      </Link>
      <Link href="/admin/orders" className={link}>
        Orders
      </Link>
    </nav>
  );
}
