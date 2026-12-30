import { type NextRequest, NextResponse } from "next/server";
import { APP_URL, AUTH_ISSUER } from "@/lib/config";
import { securityPolicy } from "@/lib/security-policy";

export function proxy(request: NextRequest) {
  const policy = securityPolicy({
    nonce: Buffer.from(crypto.randomUUID()).toString("base64"),
    appUrl: APP_URL,
    authIssuer: AUTH_ISSUER,
    development: process.env.NODE_ENV === "development",
  });
  // Next.js reads the nonce from the request's copy and adds it to its own scripts
  const headers = new Headers(request.headers);
  headers.set("Content-Security-Policy", policy);
  const response = NextResponse.next({ request: { headers } });
  response.headers.set("Content-Security-Policy", policy);
  if (APP_URL.startsWith("https:")) {
    response.headers.set("Strict-Transport-Security", "max-age=31536000");
  }
  return response;
}

export const config = { matcher: "/((?!_next/static).*)" };
