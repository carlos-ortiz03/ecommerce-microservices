import { gateway } from "./gateway";

export type Product = {
  id: string;
  sku: string;
  name: string;
  description: string | null;
  price: number;
  stock: number;
};

export type Page<T> = {
  content: T[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
};

export function listProducts(size = 20): Promise<Page<Product>> {
  return gateway(`/api/products?size=${size}`);
}
