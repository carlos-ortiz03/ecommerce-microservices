"use client";

import { useActionState } from "react";
import { addToCart } from "@/app/actions";
import { SubmitButton } from "./submit-button";

export function AddToCart({ productId, name, soldOut }: { productId: string; name: string; soldOut: boolean }) {
  const [state, action] = useActionState(addToCart, {});
  return (
    <form action={action} className="flex w-full items-center justify-between gap-2">
      <input type="hidden" name="productId" value={productId} />
      <SubmitButton disabled={soldOut} aria-label={`Add ${name} to cart`}>
        Add to cart
      </SubmitButton>
      <span role="status" className="text-sm text-muted-foreground">
        {state.message ?? (state.added ? `Added ${state.added}` : "")}
      </span>
    </form>
  );
}
