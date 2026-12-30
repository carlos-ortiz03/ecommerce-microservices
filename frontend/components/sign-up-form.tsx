"use client";

import { useActionState } from "react";
import { signUp } from "@/app/actions";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { LoginLink, ProblemAlert } from "./problem-alert";
import { SubmitButton } from "./submit-button";

export function SignUpForm() {
  const [state, action] = useActionState(signUp, {});
  if (state.created) {
    return (
      <Alert>
        <AlertTitle>Your account is ready</AlertTitle>
        <AlertDescription>
          <LoginLink>Log in as {state.email}</LoginLink>
        </AlertDescription>
      </Alert>
    );
  }
  return (
    <form action={action} className="space-y-4">
      {state.problem && <ProblemAlert problem={state.problem} />}
      <div className="space-y-2">
        <Label htmlFor="email">Email</Label>
        <Input id="email" name="email" type="email" autoComplete="username" defaultValue={state.email} required />
      </div>
      <div className="space-y-2">
        <Label htmlFor="password">Password</Label>
        <Input
          id="password"
          name="password"
          type="password"
          autoComplete="new-password"
          minLength={12}
          aria-describedby="password-hint"
          required
        />
        <p id="password-hint" className="text-sm text-muted-foreground">
          At least 12 characters
        </p>
      </div>
      <SubmitButton pendingText="Creating account…">Sign up</SubmitButton>
    </form>
  );
}
