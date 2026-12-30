type Shirt = { id: string; name: string; description: string | null; price: number; sizes: { stock: number }[] };

export function shirtData(shirt: Shirt, appUrl: string) {
  const url = new URL(`/shirts/${shirt.id}`, appUrl).href;
  return {
    "@context": "https://schema.org",
    "@type": "Product",
    name: shirt.name,
    ...(shirt.description ? { description: shirt.description } : {}),
    image: `${url}/opengraph-image`,
    offers: {
      "@type": "Offer",
      url,
      price: shirt.price.toFixed(2),
      priceCurrency: "USD",
      availability: `https://schema.org/${shirt.sizes.some((size) => size.stock > 0) ? "InStock" : "OutOfStock"}`,
    },
  };
}

// Always write JSON into a <script> through here: a name containing "</script>" would otherwise end the tag and run as HTML
export function toScriptJson(value: unknown): string {
  return JSON.stringify(value).replaceAll("<", "\\u003c");
}
