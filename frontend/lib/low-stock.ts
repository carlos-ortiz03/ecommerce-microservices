type LowProduct = { styleId: string; name: string; stock: number };

export type LowShirt = { styleId: string; name: string; soldOut: number; low: number };

// One entry per shirt, in the order given: the sizes themselves are on the shirt's own page
export function groupByShirt(products: LowProduct[]): LowShirt[] {
  const shirts = new Map<string, LowShirt>();
  for (const { styleId, name, stock } of products) {
    const shirt = shirts.get(styleId) ?? { styleId, name, soldOut: 0, low: 0 };
    if (stock === 0) shirt.soldOut++;
    else shirt.low++;
    shirts.set(styleId, shirt);
  }
  return [...shirts.values()];
}

export function countSizes(count: number): string {
  return count === 1 ? "1 size" : `${count} sizes`;
}
