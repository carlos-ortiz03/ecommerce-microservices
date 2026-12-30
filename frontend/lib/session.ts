import "server-only";
import { cookies } from "next/headers";
import { refresh, type Tokens } from "./auth";
import { COOKIE_OPTIONS } from "./config";
import { GatewayError } from "./errors";

type Session = { tokens: Tokens; endsAt: number; refreshing?: Promise<Tokens | null> };

const NAME = "shop_session";
const TWELVE_HOURS = 12 * 60 * 60;
const REFRESH_EARLY_MS = 30_000;

// Sessions live in this instance's memory: running several frontends needs a shared store such as Redis.
// Keep them on globalThis: Next.js may load this file more than once.
const shared = globalThis as typeof globalThis & { shopSessions?: Map<string, Session> };
const sessions = (shared.shopSessions ??= new Map());

export async function startSession(tokens: Tokens): Promise<void> {
  await endSession();
  const now = Date.now();
  for (const [id, session] of sessions) {
    if (session.endsAt < now) sessions.delete(id);
  }
  const id = Buffer.from(crypto.getRandomValues(new Uint8Array(32))).toString("base64url");
  sessions.set(id, { tokens, endsAt: now + TWELVE_HOURS * 1000 });
  (await cookies()).set(NAME, id, { ...COOKIE_OPTIONS, maxAge: TWELVE_HOURS });
}

// Safe while a page renders: it leaves the cookie, which means nothing without its session
export async function endSession(): Promise<Tokens | null> {
  const id = (await cookies()).get(NAME)?.value;
  const session = id ? sessions.get(id) : undefined;
  if (id) sessions.delete(id);
  return session?.tokens ?? null;
}

// Pass only this to components, never the tokens: values given to a client component reach the browser
export async function currentEmail(): Promise<string | null> {
  return (await currentSession())?.tokens.email ?? null;
}

// Use this only to choose what to show: the services decide what a login may do
export async function currentlyAdmin(): Promise<boolean> {
  return (await currentSession())?.tokens.admin ?? false;
}

export async function accessToken(): Promise<string | null> {
  const session = await currentSession();
  if (!session) return null;
  if (session.tokens.expiresAt - REFRESH_EARLY_MS > Date.now()) return session.tokens.accessToken;

  // A refresh token works only once: requests that arrive together must share one refresh
  session.refreshing ??= refresh(session.tokens).finally(() => (session.refreshing = undefined));
  let tokens: Tokens | null;
  try {
    tokens = await session.refreshing;
  } catch (cause) {
    throw new GatewayError(503, "The login could not be renewed", {}, { cause });
  }
  if (!tokens) {
    await endSession();
    return null;
  }
  session.tokens = tokens;
  return tokens.accessToken;
}

async function currentSession(): Promise<Session | null> {
  const id = (await cookies()).get(NAME)?.value;
  const session = id ? sessions.get(id) : undefined;
  return session && session.endsAt > Date.now() ? session : null;
}
