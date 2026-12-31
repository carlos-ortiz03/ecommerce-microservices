import "server-only";
import { gatewayImage, type GatewayImage } from "./gateway";
import { orOwnRead } from "./own-read";

const MAX_CACHED_BYTES = 50_000_000;
const cached = new Map<string, GatewayImage>();
const loading = new Map<string, Promise<GatewayImage>>();
let cachedBytes = 0;

// Photos must be kept here, so that showing one rarely costs a gateway call. A photo never changes under its ID.
export async function readImage(styleId: string, imageId: string): Promise<GatewayImage> {
  const path = `/api/styles/${styleId}/images/${imageId}` as const;
  const known = cached.get(path);
  if (known) {
    cached.delete(path);
    cached.set(path, known);
    return known;
  }
  const running = loading.get(path);
  if (running) return orOwnRead(running, () => gatewayImage(path));

  const request = gatewayImage(path);
  loading.set(path, request);
  try {
    const image = await request;
    keep(path, image);
    return image;
  } finally {
    loading.delete(path);
  }
}

function keep(path: string, image: GatewayImage) {
  cached.set(path, image);
  cachedBytes += image.content.byteLength;
  for (const [oldest, { content }] of cached) {
    if (cachedBytes <= MAX_CACHED_BYTES) break;
    cached.delete(oldest);
    cachedBytes -= content.byteLength;
  }
}
