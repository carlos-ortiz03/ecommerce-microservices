import "server-only";
import { notFound } from "next/navigation";
import type { NewSize } from "./admin-forms";
import { describe, GatewayError, type Problem } from "./errors";
import { gateway } from "./gateway";
import type { Page } from "./page";
import type { Product } from "./products";
import { accessToken, currentlyAdmin } from "./session";
import type { Size } from "./sizes";

export type AdminStyle = {
  id: string;
  name: string;
  description: string | null;
  price: number;
  imageId: string | null;
  version: number;
  sizes: { productId: string; sku: string; size: Size; stock: number; version: number }[];
};

export type LowStock = Product;

export const LOW_STOCK = 5;
export const LOW_STOCK_SHOWN = 20;

// Every admin page must call this first. It must not move to a layout: layouts don't run again on every visit.
export async function adminProblem(): Promise<Problem | null> {
  try {
    // Asking for the token renews an old login, which also brings the current role
    if (!(await accessToken())) return describe(new GatewayError(401, "Not logged in"));
  } catch (error) {
    return describe(error);
  }
  if (!(await currentlyAdmin())) notFound();
  return null;
}

// Admin reads must not use the shared answers in products.ts: an old version number makes every save fail
export function listAdminStyles(page: number): Promise<Page<AdminStyle>> {
  return gateway(`/api/styles?size=20&page=${page - 1}`, { login: "required" });
}

export function getAdminStyle(id: string): Promise<AdminStyle> {
  return gateway(`/api/styles/${id}`, { login: "required" });
}

export async function listLowStock(): Promise<LowStock[]> {
  const lowest = await gateway<Page<LowStock>>(`/api/products?sort=stock,id&size=${LOW_STOCK_SHOWN}`, {
    login: "required",
  });
  return lowest.content.filter((product) => product.stock <= LOW_STOCK);
}

type Details = { name: string; description: string | null; price: number };

export function createStyle(style: Details & { sizes: NewSize[] }): Promise<AdminStyle> {
  return gateway("/api/styles", { login: "required", body: style });
}

export function updateStyle(id: string, style: Details & { version: number }): Promise<AdminStyle> {
  return gateway(`/api/styles/${id}`, { login: "required", method: "PUT", body: style });
}

export function addSize(styleId: string, size: NewSize): Promise<AdminStyle> {
  return gateway(`/api/styles/${styleId}/sizes`, { login: "required", body: size });
}

// Send the same key again only for the same change: the stock then changes once, however often it arrives
export function changeStock(productId: string, change: number, key: string): Promise<Product> {
  return gateway(`/api/products/${productId}/stock-changes`, {
    login: "required",
    body: { change },
    headers: { "Idempotency-Key": key },
  });
}

export function replacePhoto(styleId: string, photo: Blob): Promise<AdminStyle> {
  return gateway(`/api/styles/${styleId}/image`, { login: "required", method: "PUT", body: photo });
}

export function deletePhoto(styleId: string): Promise<AdminStyle> {
  return gateway(`/api/styles/${styleId}/image`, { login: "required", method: "DELETE" });
}
