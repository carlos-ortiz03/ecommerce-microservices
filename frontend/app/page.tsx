import Link from "next/link";
import { AddToCart } from "@/components/add-to-cart";
import { Pager } from "@/components/pager";
import { ProblemAlert } from "@/components/problem-alert";
import { ShirtPicture } from "@/components/shirt-picture";
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card";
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
            <Card className="h-full pt-0">
              <Link
                href={`/shirts/${style.id}`}
                tabIndex={-1}
                aria-hidden="true"
                className="flex aspect-[4/3] items-center justify-center bg-picture"
              >
                <ShirtPicture name={style.name} className="h-5/6" />
              </Link>
              <CardHeader>
                <CardTitle>
                  <Link href={`/shirts/${style.id}`} className="underline-offset-4 hover:underline">
                    {style.name}
                  </Link>
                </CardTitle>
                <CardDescription>{style.description}</CardDescription>
              </CardHeader>
              <CardContent className="mt-auto">
                <span className="text-lg font-semibold">{formatMoney(style.price)}</span>
              </CardContent>
              <CardFooter>
                <AddToCart name={style.name} sizes={style.sizes} />
              </CardFooter>
            </Card>
          </li>
        ))}
      </ul>
      <Pager path="/" current={page} total={styles.page.totalPages} />
    </>
  );
}
