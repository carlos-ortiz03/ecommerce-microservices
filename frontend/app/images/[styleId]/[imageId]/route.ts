import { isUuid } from "@/lib/cart";
import { GatewayError } from "@/lib/errors";
import { readImage } from "@/lib/images";

export async function GET(_: Request, { params }: RouteContext<"/images/[styleId]/[imageId]">) {
  const { styleId, imageId } = await params;
  if (!isUuid(styleId) || !isUuid(imageId)) return new Response(null, { status: 404 });
  try {
    const { content, type } = await readImage(styleId, imageId);
    return new Response(content, {
      headers: { "Content-Type": type, "Cache-Control": "public, max-age=31536000, immutable" },
    });
  } catch (error) {
    if (!(error instanceof GatewayError)) throw error;
    return new Response(null, { status: error.status, headers: { "Cache-Control": "no-store" } });
  }
}
