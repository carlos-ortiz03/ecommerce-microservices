"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";

// Render this only while something can still change. It slows down after 10 tries to stay under the rate limit.
export function AutoRefresh() {
  const router = useRouter();
  useEffect(() => {
    let tries = 0;
    let timer: ReturnType<typeof setTimeout>;
    const schedule = () => {
      timer = setTimeout(() => {
        if (!document.hidden) {
          tries++;
          router.refresh();
        }
        schedule();
      }, tries < 10 ? 1_000 : 5_000);
    };
    schedule();
    return () => clearTimeout(timer);
  }, [router]);
  return null;
}
