import "server-only";
import { gateway } from "./gateway";
import type { Page } from "./page";
import { currentEmail } from "./session";

export type Product = {
  id: string;
  sku: string;
  name: string;
  description: string | null;
  price: number;
  stock: number;
};

const SHARE_MS = 10_000;
const MAX_SHARED = 500;
const shared = new Map<string, { until: number; answer: Promise<unknown> }>();

export function listProducts(page: number): Promise<Page<Product>> {
  return share(`/api/products?size=12&page=${page - 1}`);
}

// Customers get a fresh price, counted under their own limit; guests get a shared answer
export async function getProduct(id: string): Promise<Product> {
  const path = `/api/products/${id}` as const;
  return (await currentEmail()) ? gateway(path, { login: "optional" }) : share(path);
}

// The gateway counts all guests as one caller, because their requests come from this server.
// Reads made for guests must go through here, or a few visitors use up the limit for everyone.
function share<T>(path: `/api/${string}`): Promise<T> {
  const recent = shared.get(path);
  if (recent && recent.until > Date.now()) return recent.answer as Promise<T>;

  const answer = gateway<T>(path);
  if (shared.size >= MAX_SHARED) shared.clear();
  shared.set(path, { until: Date.now() + SHARE_MS, answer });
  answer.catch(() => shared.delete(path));
  return answer;
}
