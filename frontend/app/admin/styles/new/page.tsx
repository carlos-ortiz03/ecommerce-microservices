import type { Metadata } from "next";
import { NewShirtForm } from "@/components/admin-forms";
import { AdminNav } from "@/components/admin-nav";
import { ProblemAlert } from "@/components/problem-alert";
import { adminProblem } from "@/lib/admin";

export const metadata: Metadata = { title: "Add a shirt" };

export default async function NewShirtPage() {
  const problem = await adminProblem();
  if (problem) return <ProblemAlert problem={problem} returnTo="/admin/styles/new" />;
  return (
    <>
      <AdminNav />
      <h1 className="mb-6 text-3xl font-semibold tracking-tight">Add a shirt</h1>
      <NewShirtForm />
    </>
  );
}
