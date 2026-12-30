import Link from "next/link";

export default function NotFound() {
  return (
    <>
      <h1 className="mb-4 text-3xl font-semibold tracking-tight">Page not found</h1>
      <Link href="/" className="underline underline-offset-4">
        See the shirts
      </Link>
    </>
  );
}
