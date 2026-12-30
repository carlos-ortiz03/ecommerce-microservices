"use client";

import { useActionState } from "react";
import { checkout } from "@/app/actions";
import { ProblemAlert } from "./problem-alert";
import { SubmitButton } from "./submit-button";

export function CheckoutForm({ cartKey }: { cartKey: string }) {
  const [problem, action] = useActionState(checkout, null);
  return (
    <form action={action} className="space-y-4">
      <input type="hidden" name="cartKey" value={cartKey} />
      {problem && <ProblemAlert problem={problem} returnTo="/cart" />}
      <SubmitButton size="lg" pendingText="Placing order…">
        Place order
      </SubmitButton>
    </form>
  );
}
