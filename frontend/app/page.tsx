import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { GatewayError } from "@/lib/gateway";
import { listProducts } from "@/lib/products";

async function countProducts(): Promise<number | null> {
  try {
    const { page } = await listProducts(1);
    return page.totalElements;
  } catch (error) {
    if (!(error instanceof GatewayError)) throw error;
    console.error("Could not load the catalog", error);
    return null;
  }
}

export default async function HomePage() {
  const count = await countProducts();
  return (
    <>
      <h1 className="mb-4 text-3xl font-semibold tracking-tight">E-commerce microservices</h1>
      {count === null ? (
        <Alert variant="destructive">
          <AlertTitle>The shop can&apos;t be reached right now</AlertTitle>
          <AlertDescription>Try again in a moment.</AlertDescription>
        </Alert>
      ) : (
        <p className="text-muted-foreground">Products in the catalog: {count}</p>
      )}
    </>
  );
}
