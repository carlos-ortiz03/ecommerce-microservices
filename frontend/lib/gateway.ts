import "server-only";
import { connection } from "next/server";
import { GATEWAY_URL } from "./config";
import { GatewayError } from "./errors";
import { accessToken, endSession } from "./session";

// Keep this longer than the gateway's own 10 s read timeout, so its error answers arrive first
const TIMEOUT_MS = 12_000;

type Options = {
  login?: "none" | "optional" | "required";
  method?: "POST" | "PUT";
  body?: unknown;
  headers?: Record<string, string>;
};

// Every backend call must go through here, and only to the gateway, never straight to a service
export async function gateway<T>(path: `/api/${string}`, options: Options = {}): Promise<T> {
  // Keep this first: it stops the build from saving one answer and showing it to everyone
  await connection();
  const { login = "none", method = "POST", body, headers } = options;
  const token = login === "none" ? null : await accessToken();
  if (login === "required" && !token) {
    throw new GatewayError(401, "Not logged in");
  }
  const response = await send(path, {
    method: body === undefined ? "GET" : method,
    body: body === undefined ? undefined : JSON.stringify(body),
    headers: {
      Accept: "application/json",
      ...(body === undefined ? {} : { "Content-Type": "application/json" }),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
  });
  const answer = await response.json().catch(() => null);
  if (response.status === 401 && token) await endSession();
  if (!response.ok) {
    throw new GatewayError(response.status, answer?.detail ?? response.statusText, answer?.errors);
  }
  if (answer === null) {
    throw new GatewayError(502, "The gateway's answer could not be read");
  }
  return answer;
}

async function send(path: string, init: RequestInit): Promise<Response> {
  try {
    return await fetch(new URL(path, GATEWAY_URL), { ...init, signal: AbortSignal.timeout(TIMEOUT_MS) });
  } catch (cause) {
    throw new GatewayError(503, "The gateway did not answer", {}, { cause });
  }
}
