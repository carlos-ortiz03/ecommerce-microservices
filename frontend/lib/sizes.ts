export const SIZES = ["XS", "S", "M", "L", "XL", "XXL", "ONE_SIZE"] as const;

export type Size = (typeof SIZES)[number];

export function isSize(value: unknown): value is Size {
  return SIZES.includes(value as Size);
}
