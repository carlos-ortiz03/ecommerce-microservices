import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { AddSizeForm, EditShirtForm, PhotoForm, StockForm } from "@/components/admin-forms";
import { AdminNav } from "@/components/admin-nav";
import { ProblemAlert } from "@/components/problem-alert";
import { adminProblem, getAdminStyle } from "@/lib/admin";
import { isUuid } from "@/lib/cart";
import { describe, GatewayError } from "@/lib/errors";
import { SIZES } from "@/lib/sizes";

export const metadata: Metadata = { title: "Edit shirt" };

export default async function EditShirtPage({ params, searchParams }: PageProps<"/admin/styles/[id]">) {
  const { id } = await params;
  const problem = await adminProblem();
  if (problem) return <ProblemAlert problem={problem} returnTo="/admin" />;
  if (!isUuid(id)) notFound();
  const style = await getAdminStyle(id).catch((error) => {
    if (error instanceof GatewayError && error.status === 404) notFound();
    return describe(error);
  });
  if ("message" in style) return <ProblemAlert problem={style} returnTo={`/admin/styles/${id}`} />;
  return (
    <>
      <AdminNav />
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">{style.name}</h1>
      {(await searchParams).photo === "failed" && !style.imageId && (
        <div className="mb-6">
          <ProblemAlert problem={{ message: "The shirt was added, but its photo wasn't saved. Try the photo again below." }} />
        </div>
      )}
      <EditShirtForm key={style.id} style={style} />
      <h2 className="mt-10 mb-3 text-xl font-semibold">Photo</h2>
      <PhotoForm key={`${style.id}-${style.imageId}`} style={style} />
      <h2 className="mt-10 mb-3 text-xl font-semibold">Stock</h2>
      <ul className="max-w-xl divide-y border-y">
        {SIZES.map((size) => {
          const existing = style.sizes.find((candidate) => candidate.size === size);
          return (
            <li key={existing?.productId ?? `${style.id}-${size}`}>
              {existing ? <StockForm styleId={style.id} size={existing} firstKey={crypto.randomUUID()} /> : <AddSizeForm styleId={style.id} size={size} />}
            </li>
          );
        })}
      </ul>
    </>
  );
}
