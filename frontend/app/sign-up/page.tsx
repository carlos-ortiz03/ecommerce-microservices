import type { Metadata } from "next";
import { SignUpForm } from "@/components/sign-up-form";

export const metadata: Metadata = { title: "Sign up" };

export default function SignUpPage() {
  return (
    <div className="max-w-sm">
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">Sign up</h1>
      <SignUpForm />
    </div>
  );
}
