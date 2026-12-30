import type { Metadata } from "next";
import Link from "next/link";
import { AdminNav } from "@/components/admin-nav";
import { Pager } from "@/components/pager";
import { ProblemAlert } from "@/components/problem-alert";
import { Badge } from "@/components/ui/badge";
import { adminProblem, listAdminStyles, listLowStock, LOW_STOCK, LOW_STOCK_SHOWN } from "@/lib/admin";
import { describe } from "@/lib/errors";
import { formatMoney, formatSize, nameWithSize } from "@/lib/format";
import { pageNumber } from "@/lib/page";

export const metadata: Metadata = { title: "Admin" };

export default async function AdminPage({ searchParams }: PageProps<"/admin">) {
  const problem = await adminProblem();
  if (problem) return <ProblemAlert problem={problem} returnTo="/admin" />;
  const page = pageNumber((await searchParams).page);
  return (
    <>
      <AdminNav />
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">Shirts</h1>
      <LowStockList />
      <StyleList page={page} />
    </>
  );
}

async function LowStockList() {
  const products = await listLowStock().catch(describe);
  if ("message" in products) return <ProblemAlert problem={products} returnTo="/admin" />;
  if (products.length === 0) return null;
  return (
    <section aria-labelledby="low-stock" className="mb-8 rounded-lg border p-4">
      <h2 id="low-stock" className="mb-3 font-medium">
        Low stock ({LOW_STOCK} or fewer left)
      </h2>
      <ul className="space-y-1 text-sm">
        {products.map((product) => (
          <li key={product.id} className="flex items-center gap-3">
            <Link href={`/admin/styles/${product.styleId}`} className="underline-offset-4 hover:underline">
              {nameWithSize(product.name, product.size)}
            </Link>
            <Badge variant={product.stock === 0 ? "destructive" : "secondary"}>
              {product.stock === 0 ? "Sold out" : `${product.stock} left`}
            </Badge>
          </li>
        ))}
      </ul>
      {products.length === LOW_STOCK_SHOWN && (
        <p className="mt-3 text-sm text-muted-foreground">Only the {LOW_STOCK_SHOWN} lowest are shown.</p>
      )}
    </section>
  );
}

async function StyleList({ page }: { page: number }) {
  const styles = await listAdminStyles(page).catch(describe);
  if ("message" in styles) return <ProblemAlert problem={styles} returnTo="/admin" />;
  if (styles.content.length === 0) return <p className="text-muted-foreground">No shirts here yet.</p>;
  return (
    <>
      <ul className="divide-y border-y">
        {styles.content.map((style) => (
          <li key={style.id}>
            <Link href={`/admin/styles/${style.id}`} className="flex flex-wrap items-center gap-x-4 gap-y-1 py-4 hover:bg-muted/50">
              <span className="min-w-40 flex-1">
                <span className="block font-medium">{style.name}</span>
                <span className="text-sm text-muted-foreground">
                  {style.sizes.map(({ size, stock }) => `${formatSize(size)}: ${stock}`).join(", ") || "No sizes"}
                </span>
              </span>
              <span>{formatMoney(style.price)}</span>
            </Link>
          </li>
        ))}
      </ul>
      <Pager path="/admin" current={page} total={styles.page.totalPages} />
    </>
  );
}
