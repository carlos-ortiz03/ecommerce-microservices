"use client";

import { Button } from "@/components/ui/button";

export default function ErrorPage({ retry }: { retry: () => void }) {
  return (
    <>
      <h1 className="mb-4 text-3xl font-semibold tracking-tight">Something went wrong</h1>
      <Button onClick={retry}>Try again</Button>
    </>
  );
}
