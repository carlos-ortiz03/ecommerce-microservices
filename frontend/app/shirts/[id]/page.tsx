import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { AddToCart } from "@/components/add-to-cart";
import { ProblemAlert } from "@/components/problem-alert";
import { ShirtPicture } from "@/components/shirt-picture";
import { APP_URL } from "@/lib/config";
import { describe, GatewayError } from "@/lib/errors";
import { formatMoney } from "@/lib/format";
import { findStyle } from "@/lib/products";
import { shirtData, toScriptJson } from "@/lib/structured-data";

export async function generateMetadata({ params }: PageProps<"/shirts/[id]">): Promise<Metadata> {
  const { id } = await params;
  const style = await findStyle(id).catch((error) => {
    if (error instanceof GatewayError) return undefined;
    throw error;
  });
  if (style === null) notFound();
  if (!style) return { title: "Shirt" };
  const description = `${style.description ?? style.name} ${formatMoney(style.price)}`;
  const path = `/shirts/${style.id}`;
  return {
    title: style.name,
    description,
    alternates: { canonical: path },
    openGraph: { type: "website", siteName: "Shirt Shop", title: style.name, description, url: path },
  };
}

export default async function ShirtPage({ params }: PageProps<"/shirts/[id]">) {
  const { id } = await params;
  const style = await findStyle(id).catch(describe);
  if (!style) notFound();
  if ("message" in style) return <ProblemAlert problem={style} />;
  const stock = style.sizes.reduce((sum, size) => sum + size.stock, 0);
  return (
    <>
      <script
        type="application/ld+json"
        dangerouslySetInnerHTML={{ __html: toScriptJson(shirtData(style, APP_URL)) }}
      />
      <Link href="/" className="text-sm text-muted-foreground underline-offset-4 hover:underline">
        All shirts
      </Link>
      <div className="mt-4 grid gap-8 md:grid-cols-2">
        <div className="flex aspect-square items-center justify-center rounded-xl bg-picture">
          <ShirtPicture name={style.name} className="size-4/5" />
        </div>
        <div className="space-y-5">
          <h1 className="text-3xl font-semibold tracking-tight">{style.name}</h1>
          <p className="text-2xl">{formatMoney(style.price)}</p>
          {style.description && <p className="text-muted-foreground">{style.description}</p>}
          {stock > 0 && <h2 className="text-sm font-medium">Size</h2>}
          <AddToCart name={style.name} sizes={style.sizes} />
        </div>
      </div>
    </>
  );
}
