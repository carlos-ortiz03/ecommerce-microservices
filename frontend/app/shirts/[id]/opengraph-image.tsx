import { PREVIEW_SIZE, previewImage } from "@/components/preview-image";
import { formatMoney } from "@/lib/format";
import { readImage } from "@/lib/images";
import { findStyle } from "@/lib/products";

export const alt = "The shirt with its name and price";
export const size = PREVIEW_SIZE;
export const contentType = "image/png";

export default async function PreviewImage({ params }: { params: Promise<{ id: string }> }) {
  const style = await findStyle((await params).id);
  if (!style) return new Response(null, { status: 404 });
  // A preview with the drawing is better than none
  const photo = style.imageId ? await readImage(style.id, style.imageId).catch(() => null) : null;
  return previewImage({ picture: style.name, photo, title: style.name, detail: formatMoney(style.price) });
}
