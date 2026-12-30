import { SIZES, type Size } from "./sizes.ts";

export type NewSize = { sku: string; size: Size; stock: number };

export type Values = Record<string, string>;

type Parsed<T> = { value: T } | { message: string };

export function textValues(form: FormData): Values {
  const values: Values = {};
  for (const [name, value] of form) {
    if (typeof value === "string" && !name.startsWith("$")) values[name] = value;
  }
  return values;
}

export function parseDetails(values: Values): Parsed<{ name: string; description: string | null; price: number }> {
  const name = values.name?.trim();
  if (!name) return { message: "Give the shirt a name." };
  const price = values.price?.trim() ?? "";
  if (!/^\d{1,10}(\.\d{1,2})?$/.test(price)) return { message: "The price must be an amount such as 24.99." };
  // Browsers send line breaks as \r\n: without this, saving an unchanged description would change it
  const description = values.description?.replaceAll("\r\n", "\n").trim() || null;
  return { value: { name, description, price: Number(price) } };
}

// Never read an empty field as 0: that would mark a size as sold out by accident
export function parseWholeNumber(value: string | undefined): number | null {
  const text = value?.trim() ?? "";
  return /^\d{1,9}$/.test(text) ? Number(text) : null;
}

export function parseStockChange(amount: string | undefined, direction: string | undefined): Parsed<number> {
  const count = parseWholeNumber(amount);
  if (count === null || count === 0 || count > 1_000_000) {
    return { message: "Enter how many to add or remove, as a whole number from 1 to 1,000,000." };
  }
  if (direction !== "add" && direction !== "remove") return { message: "Choose Add or Remove." };
  return { value: direction === "add" ? count : -count };
}

export function parseNewSize(size: Size, sku: string | undefined, stock: string | undefined): Parsed<NewSize> {
  const code = sku?.trim().toUpperCase();
  if (!code) return { message: `Size ${size} needs a SKU.` };
  const count = parseWholeNumber(stock);
  if (count === null) return { message: `The stock of size ${size} must be a whole number, 0 or more.` };
  return { value: { sku: code, size, stock: count } };
}

export function parseNewSizes(values: Values): Parsed<NewSize[]> {
  const sizes: NewSize[] = [];
  for (const size of SIZES) {
    const sku = values[`sku-${size}`];
    const stock = values[`stock-${size}`];
    if (!sku?.trim() && !stock?.trim()) continue;
    const parsed = parseNewSize(size, sku, stock);
    if ("message" in parsed) return parsed;
    sizes.push(parsed.value);
  }
  return sizes.length > 0 ? { value: sizes } : { message: "Fill in at least one size." };
}
