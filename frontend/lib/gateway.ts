import "server-only";
import { connection } from "next/server";

// Never give this a NEXT_PUBLIC_ name: Next.js copies those values into the browser's JavaScript
const GATEWAY_URL = process.env.GATEWAY_URL ?? "http://localhost:8080";

// Keep this longer than the gateway's own 10 s read timeout, so its error answers arrive first
const TIMEOUT_MS = 12_000;

// Pages must catch only this and let every other error through: Next.js uses thrown errors internally
export class GatewayError extends Error {
  constructor(
    readonly status: number,
    detail: string,
    options?: ErrorOptions,
  ) {
    super(detail, options);
    this.name = "GatewayError";
  }
}

// Every backend call must go through here, and only to the gateway, never straight to a service
export async function gateway<T>(path: `/api/${string}`): Promise<T> {
  // Keep this first: it stops the build from saving one answer and showing it to everyone
  await connection();
  const response = await send(path);
  const body = await response.json().catch(() => null);
  if (!response.ok) {
    throw new GatewayError(response.status, body?.detail ?? response.statusText);
  }
  if (body === null) {
    throw new GatewayError(502, "The gateway's answer could not be read");
  }
  return body;
}

async function send(path: string): Promise<Response> {
  try {
    return await fetch(new URL(path, GATEWAY_URL), {
      headers: { Accept: "application/json" },
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
  } catch (cause) {
    throw new GatewayError(503, "The gateway did not answer", { cause });
  }
}
