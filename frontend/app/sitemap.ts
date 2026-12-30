import type { MetadataRoute } from "next";
import { APP_URL } from "@/lib/config";
import { listAllStyles } from "@/lib/products";

export default async function sitemap(): Promise<MetadataRoute.Sitemap> {
  const styles = await listAllStyles();
  return [
    { url: new URL("/", APP_URL).href },
    ...styles.map(({ id, updatedAt }) => ({ url: new URL(`/shirts/${id}`, APP_URL).href, lastModified: updatedAt })),
  ];
}
