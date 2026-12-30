"use client";

import { useActionState } from "react";
import { addShirtSize, createShirt, type FormState, saveShirt, saveStock } from "@/app/admin/actions";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import type { AdminStyle } from "@/lib/admin";
import type { Values } from "@/lib/admin-forms";
import { formatSize } from "@/lib/format";
import { SIZES, type Size } from "@/lib/sizes";
import { ProblemAlert } from "./problem-alert";
import { SubmitButton } from "./submit-button";

const SKU_RULE = {
  pattern: "[A-Za-z0-9]+(-[A-Za-z0-9]+)*",
  title: "Letters and digits, separated by single dashes",
  maxLength: 64,
};

export function NewShirtForm() {
  const [state, action] = useActionState<FormState, FormData>(createShirt, { values: {} });
  return (
    <form action={action} autoComplete="off" className="max-w-xl space-y-6">
      <Outcome state={state} path="/admin/styles/new" />
      <DetailFields values={state.values} />
      <fieldset className="space-y-3">
        <legend className="mb-3 text-sm font-medium">Sizes (leave the ones you don&apos;t sell empty)</legend>
        {SIZES.map((size) => (
          <div key={size} className="flex items-center gap-3">
            <span className="w-20 text-sm">{formatSize(size)}</span>
            <Input
              name={`sku-${size}`}
              aria-label={`SKU of size ${formatSize(size)}`}
              placeholder="SKU"
              defaultValue={state.values[`sku-${size}`]}
              className="flex-1"
              {...SKU_RULE}
            />
            <StockInput name={`stock-${size}`} size={size} value={state.values[`stock-${size}`]} />
          </div>
        ))}
      </fieldset>
      <SubmitButton pendingText="Adding…">Add shirt</SubmitButton>
    </form>
  );
}

export function EditShirtForm({ style }: { style: AdminStyle }) {
  const [state, action] = useActionState<FormState, FormData>(saveShirt, {
    values: {
      name: style.name,
      description: style.description ?? "",
      price: style.price.toFixed(2),
      version: String(style.version),
    },
  });
  return (
    <form action={action} autoComplete="off" className="max-w-xl space-y-6">
      <Outcome state={state} path={`/admin/styles/${style.id}`} />
      <input type="hidden" name="id" value={style.id} />
      <input type="hidden" name="version" value={state.values.version} />
      <DetailFields values={state.values} />
      <SubmitButton pendingText="Saving…">Save</SubmitButton>
    </form>
  );
}

export function StockForm({ styleId, size }: { styleId: string; size: AdminStyle["sizes"][number] }) {
  const [state, action] = useActionState<FormState, FormData>(saveStock, {
    values: { stock: String(size.stock), version: String(size.version) },
  });
  return (
    <form action={action} autoComplete="off" className="space-y-3 py-3">
      <Outcome state={state} path={`/admin/styles/${styleId}`} />
      <input type="hidden" name="productId" value={size.productId} />
      <input type="hidden" name="version" value={state.values.version} />
      <div className="flex items-center gap-3">
        <span className="w-20 text-sm">{formatSize(size.size)}</span>
        <span className="flex-1 text-sm text-muted-foreground">{size.sku}</span>
        <StockInput name="stock" size={size.size} value={state.values.stock} required />
        <SubmitButton variant="outline" className="w-16" aria-label={`Save stock of size ${formatSize(size.size)}`}>
          Save
        </SubmitButton>
      </div>
    </form>
  );
}

export function AddSizeForm({ styleId, size }: { styleId: string; size: Size }) {
  const [state, action] = useActionState<FormState, FormData>(addShirtSize, { values: {} });
  return (
    <form action={action} autoComplete="off" className="space-y-3 py-3">
      <Outcome state={state} path={`/admin/styles/${styleId}`} />
      <input type="hidden" name="styleId" value={styleId} />
      <input type="hidden" name="size" value={size} />
      <div className="flex items-center gap-3">
        <span className="w-20 text-sm">{formatSize(size)}</span>
        <Input
          name="sku"
          aria-label={`SKU of size ${formatSize(size)}`}
          placeholder="SKU"
          defaultValue={state.values.sku}
          className="flex-1"
          required
          {...SKU_RULE}
        />
        <StockInput name="stock" size={size} value={state.values.stock} required />
        <SubmitButton variant="outline" className="w-16" aria-label={`Add size ${formatSize(size)}`}>
          Add
        </SubmitButton>
      </div>
    </form>
  );
}

function DetailFields({ values }: { values: Values }) {
  return (
    <>
      <div className="space-y-2">
        <Label htmlFor="name">Name</Label>
        <Input id="name" name="name" maxLength={255} defaultValue={values.name} required />
      </div>
      <div className="space-y-2">
        <Label htmlFor="description">Description (optional)</Label>
        <Textarea id="description" name="description" maxLength={2000} defaultValue={values.description} />
      </div>
      <div className="space-y-2">
        <Label htmlFor="price">Price in USD</Label>
        <Input
          id="price"
          name="price"
          type="number"
          min={0}
          step="0.01"
          defaultValue={values.price}
          className="max-w-32"
          required
        />
      </div>
    </>
  );
}

function StockInput({ name, size, value, required }: { name: string; size: Size; value?: string; required?: boolean }) {
  return (
    <Input
      name={name}
      type="number"
      min={0}
      step={1}
      aria-label={`Stock of size ${formatSize(size)}`}
      placeholder="Stock"
      defaultValue={value}
      className="w-24"
      required={required}
    />
  );
}

function Outcome({ state, path }: { state: FormState; path: string }) {
  if (state.problem?.stale) {
    return (
      <Alert variant="destructive">
        <AlertTitle>{state.problem.message}</AlertTitle>
        <AlertDescription>
          {/* Must stay a plain link: only a full page load replaces the values this form holds */}
          <a href={path}>Reload to see the current values</a>
        </AlertDescription>
      </Alert>
    );
  }
  if (state.problem) return <ProblemAlert problem={state.problem} returnTo={path} />;
  return (
    <p role="status" className="text-sm text-muted-foreground empty:hidden">
      {state.saved ? "Saved" : ""}
    </p>
  );
}
