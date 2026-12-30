import { PREVIEW_SIZE, previewImage } from "@/components/preview-image";

export const alt = "Shirt Shop";
export const size = PREVIEW_SIZE;
export const contentType = "image/png";

export default function PreviewImage() {
  return previewImage({
    picture: "Oxford Button-Down, Blue",
    title: "Shirts for every day",
    detail: "T-shirts, polos and button-downs",
  });
}
