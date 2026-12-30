import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import type { Problem } from "@/lib/errors";

export function ProblemAlert({ problem, returnTo = "/" }: { problem: Problem; returnTo?: string }) {
  if (problem.loginNeeded) {
    return (
      <Alert>
        <AlertTitle>{problem.message}</AlertTitle>
        <AlertDescription>
          <LoginLink returnTo={returnTo}>Log in</LoginLink>
        </AlertDescription>
      </Alert>
    );
  }
  return (
    <Alert variant="destructive">
      <AlertTitle>{problem.message}</AlertTitle>
    </Alert>
  );
}

// Must stay a plain link: next/link loads pages in the background, which would start a login nobody asked for
export function LoginLink({
  returnTo = "/",
  className = "underline underline-offset-4",
  children,
}: {
  returnTo?: string;
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <a href={`/api/auth/login?returnTo=${encodeURIComponent(returnTo)}`} className={className}>
      {children}
    </a>
  );
}
