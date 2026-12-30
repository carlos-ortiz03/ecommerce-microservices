import Link from "next/link";
import { Pager } from "@/components/pager";
import { ProblemAlert } from "@/components/problem-alert";
import { ShirtImage } from "@/components/shirt-image";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { describe } from "@/lib/errors";
import { formatMoney } from "@/lib/format";
import { pageNumber } from "@/lib/page";
import { listStyles } from "@/lib/products";

export default async function StylesPage({ searchParams }: PageProps<"/">) {
  const { page, login } = await searchParams;
  return (
    <>
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">Shirts</h1>
      {login === "failed" && (
        <div className="mb-6">
          <ProblemAlert problem={{ message: "The login didn't work. Try logging in again." }} />
        </div>
      )}
      <StyleList page={pageNumber(page)} />
    </>
  );
}

async function StyleList({ page }: { page: number }) {
  const styles = await listStyles(page).catch(describe);
  if ("message" in styles) return <ProblemAlert problem={styles} />;
  if (styles.content.length === 0) return <p className="text-muted-foreground">No shirts here yet.</p>;
  return (
    <>
      <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {styles.content.map((style) => (
          <li key={style.id}>
            <Link href={`/shirts/${style.id}`} className="group block h-full rounded-xl">
              <Card className="h-full pt-0">
                <ShirtImage name={style.name} styleId={style.id} imageId={style.imageId} className="aspect-square" />
                <CardHeader>
                  <CardTitle className="underline-offset-4 group-hover:underline">{style.name}</CardTitle>
                  <CardDescription>{style.description}</CardDescription>
                </CardHeader>
                <CardContent className="mt-auto flex items-center gap-3">
                  <span className="text-lg font-semibold">{formatMoney(style.price)}</span>
                  {style.sizes.every((size) => size.stock === 0) && <Badge variant="secondary">Sold out</Badge>}
                </CardContent>
              </Card>
            </Link>
          </li>
        ))}
      </ul>
      <Pager path="/" current={page} total={styles.page.totalPages} />
    </>
  );
}
