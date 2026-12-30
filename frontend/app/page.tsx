import { Shirt } from "lucide-react";
import { AddToCart } from "@/components/add-to-cart";
import { Pager } from "@/components/pager";
import { ProblemAlert } from "@/components/problem-alert";
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card";
import { describe } from "@/lib/errors";
import { formatMoney } from "@/lib/format";
import { pageNumber } from "@/lib/page";
import { listProducts } from "@/lib/products";

export default async function ProductsPage({ searchParams }: PageProps<"/">) {
  const { page, login } = await searchParams;
  return (
    <>
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">Shirts</h1>
      {login === "failed" && (
        <div className="mb-6">
          <ProblemAlert problem={{ message: "The login didn't work. Try logging in again." }} />
        </div>
      )}
      <ProductList page={pageNumber(page)} />
    </>
  );
}

async function ProductList({ page }: { page: number }) {
  const products = await listProducts(page).catch(describe);
  if ("message" in products) return <ProblemAlert problem={products} />;
  if (products.content.length === 0) return <p className="text-muted-foreground">No shirts here yet.</p>;
  return (
    <>
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {products.content.map((product) => (
          <li key={product.id}>
            <Card className="h-full pt-0">
              <div className="flex aspect-[4/3] items-center justify-center bg-muted text-muted-foreground">
                <Shirt aria-hidden className="size-24" strokeWidth={1} />
              </div>
              <CardHeader>
                <CardTitle>{product.name}</CardTitle>
                <CardDescription>{product.description ?? product.sku}</CardDescription>
              </CardHeader>
              <CardContent className="mt-auto flex items-baseline justify-between">
                <span className="text-lg font-semibold">{formatMoney(product.price)}</span>
                <span className="text-muted-foreground">
                  {product.stock > 0 ? `${product.stock} in stock` : "Out of stock"}
                </span>
              </CardContent>
              <CardFooter>
                <AddToCart productId={product.id} name={product.name} soldOut={product.stock === 0} />
              </CardFooter>
            </Card>
          </li>
        ))}
      </ul>
      <Pager path="/" current={page} total={products.page.totalPages} />
    </>
  );
}
