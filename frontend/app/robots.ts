import type { MetadataRoute } from "next";
import { connection } from "next/server";
import { APP_URL } from "@/lib/config";

export default async function robots(): Promise<MetadataRoute.Robots> {
  // Without this the build saves its own APP_URL, which is localhost
  await connection();
  return {
    rules: { userAgent: "*", allow: "/", disallow: ["/admin", "/api/", "/cart", "/checkout", "/orders", "/sign-up"] },
    sitemap: new URL("/sitemap.xml", APP_URL).href,
  };
}
