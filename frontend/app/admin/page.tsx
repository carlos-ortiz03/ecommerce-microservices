import type { Metadata } from "next";
import Link from "next/link";
import { AdminNav } from "@/components/admin-nav";
import { Pager } from "@/components/pager";
import { ProblemAlert } from "@/components/problem-alert";
import { ShirtImage } from "@/components/shirt-image";
import { Badge } from "@/components/ui/badge";
import { adminProblem, listAdminStyles, listLowStock, LOW_STOCK, LOW_STOCK_SHOWN } from "@/lib/admin";
import { describe } from "@/lib/errors";
import { formatMoney } from "@/lib/format";
import { countSizes, groupByShirt } from "@/lib/low-stock";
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
        {groupByShirt(products).map((shirt) => (
          <li key={shirt.styleId} className="flex flex-wrap items-center gap-3">
            <Link href={`/admin/styles/${shirt.styleId}`} className="underline-offset-4 hover:underline">
              {shirt.name}
            </Link>
            {shirt.soldOut > 0 && <Badge variant="destructive">{countSizes(shirt.soldOut)} sold out</Badge>}
            {shirt.low > 0 && <Badge variant="secondary">{countSizes(shirt.low)} low</Badge>}
          </li>
        ))}
      </ul>
      {products.length === LOW_STOCK_SHOWN && (
        <p className="mt-3 text-sm text-muted-foreground">Only the {LOW_STOCK_SHOWN} lowest sizes are counted.</p>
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
            <Link href={`/admin/styles/${style.id}`} className="flex items-center gap-4 py-3 hover:bg-muted/50">
              <ShirtImage name={style.name} styleId={style.id} imageId={style.imageId} className="size-14 rounded-lg" />
              <span className="flex-1">
                <span className="block font-medium">{style.name}</span>
                <span className="text-sm text-muted-foreground">
                  {describeStock(style.sizes.reduce((sum, size) => sum + size.stock, 0))}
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

function describeStock(stock: number): string {
  return stock === 0 ? "Sold out" : `${stock} in stock`;
}
