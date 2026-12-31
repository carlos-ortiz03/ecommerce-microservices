import "server-only";
import { headers } from "next/headers";

// Send these with every call to the gateway: it limits guests by address, and without this all visitors share one limit.
// On the server the gateway believes the header only from Caddy and this app.
export async function visitorHeaders(): Promise<Record<string, string>> {
  const address = (await headers()).get("X-Forwarded-For");
  return address ? { "X-Forwarded-For": address } : {};
}
