import Link from "next/link";
import { buttonVariants } from "@/components/ui/button";

export function Pager({ path, current, total }: { path: string; current: number; total: number }) {
  if (total <= 1) return null;
  const link = `${path}${path.includes("?") ? "&" : "?"}page=`;
  const look = buttonVariants({ variant: "outline" });
  return (
    <nav aria-label="Pages" className="mt-8 flex items-center gap-4">
      {current > 1 && (
        <Link className={look} href={`${link}${current - 1}`}>
          Previous
        </Link>
      )}
      <span className="text-sm text-muted-foreground">
        Page {current} of {total}
      </span>
      {current < total && (
        <Link className={look} href={`${link}${current + 1}`}>
          Next
        </Link>
      )}
    </nav>
  );
}
