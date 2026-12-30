"use client";

import { useActionState } from "react";
import { addToCart } from "@/app/actions";
import { formatSize } from "@/lib/format";
import type { Style } from "@/lib/products";
import { SubmitButton } from "./submit-button";

export function AddToCart({ name, sizes }: { name: string; sizes: Style["sizes"] }) {
  const [state, action] = useActionState(addToCart, {});
  const available = sizes.filter((size) => size.stock > 0);
  return (
    <form action={action} className="w-full space-y-4">
      <fieldset>
        <legend className="sr-only">Size of {name}</legend>
        <div className="flex flex-wrap gap-2">
          {sizes.map(({ productId, size, stock }) => (
            <label
              key={productId}
              className="flex h-9 min-w-9 cursor-pointer items-center justify-center rounded-lg border px-2.5 text-sm has-checked:border-primary has-checked:bg-primary has-checked:text-primary-foreground has-disabled:cursor-not-allowed has-disabled:text-muted-foreground has-disabled:line-through has-disabled:opacity-60 has-focus-visible:ring-3 has-focus-visible:ring-ring/50"
            >
              <input
                type="radio"
                name="productId"
                value={productId}
                className="sr-only"
                disabled={stock === 0}
                defaultChecked={available.length === 1 && stock > 0}
                required
              />
              {formatSize(size)}
            </label>
          ))}
        </div>
      </fieldset>
      <div className="flex items-center gap-3">
        <SubmitButton disabled={available.length === 0} aria-label={`Add ${name} to cart`}>
          {available.length === 0 ? "Sold out" : "Add to cart"}
        </SubmitButton>
        <span role="status" className="text-sm text-muted-foreground">
          {state.message ?? (state.added ? `Added ${state.added}` : "")}
        </span>
      </div>
    </form>
  );
}
