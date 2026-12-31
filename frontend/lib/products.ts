import "server-only";
import { cache } from "react";
import { isUuid } from "./cart";
import { GatewayError } from "./errors";
import { gateway } from "./gateway";
import { orOwnRead } from "./own-read";
import type { Page } from "./page";
import { currentEmail } from "./session";
import type { Size } from "./sizes";

// One size of a style: this is what goes into a cart or an order
export type Product = { id: string; styleId: string; sku: string; size: Size; name: string; price: number; imageId: string | null; stock: number };

export type Style = {
  id: string;
  name: string;
  description: string | null;
  price: number;
  imageId: string | null;
  sizes: { productId: string; size: Size; stock: number }[];
  updatedAt: string;
};

const SHARE_MS = 10_000;
const MAX_SHARED = 500;
const shared = new Map<string, { until: number; answer: Promise<unknown> }>();

export function listStyles(page: number): Promise<Page<Style>> {
  return share(`/api/styles?size=12&page=${page - 1}`);
}

export async function listAllStyles(): Promise<Style[]> {
  const read = (page: number) => share<Page<Style>>(`/api/styles?size=100&page=${page}`);
  const first = await read(0);
  const styles = [...first.content];
  for (let page = 1; page < first.page.totalPages; page++) {
    styles.push(...(await read(page)).content);
  }
  return styles;
}

export const findStyle = cache(async (id: string): Promise<Style | null> => {
  if (!isUuid(id)) return null;
  try {
    return await share<Style>(`/api/styles/${id}`);
  } catch (error) {
    if (error instanceof GatewayError && error.status === 404) return null;
    throw error;
  }
});

// Customers get a fresh price, counted under their own limit; guests get a shared answer
export async function getProduct(id: string): Promise<Product> {
  const path = `/api/products/${id}` as const;
  return (await currentEmail()) ? gateway(path, { login: "optional" }) : share(path);
}

// Reads made for guests must go through here: without Caddy in front, the gateway counts all guests as one caller
function share<T>(path: `/api/${string}`): Promise<T> {
  const recent = shared.get(path);
  if (recent && recent.until > Date.now()) {
    return orOwnRead(recent.answer as Promise<T>, () => gateway<T>(path));
  }

  const answer = gateway<T>(path);
  if (shared.size >= MAX_SHARED) shared.clear();
  shared.set(path, { until: Date.now() + SHARE_MS, answer });
  answer.catch(() => shared.delete(path));
  return answer;
}
