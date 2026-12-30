import { cn } from "@/lib/utils";
import { ShirtPicture } from "./shirt-picture";

type Props = { name: string; styleId: string; imageId: string | null; className?: string };

// The shirt's photo, or a drawing while it has none. Always show the name next to it: the picture itself has no text for screen readers.
export function ShirtImage({ name, styleId, imageId, className }: Props) {
  return (
    <span className={cn("flex items-center justify-center overflow-hidden bg-picture", className)}>
      {imageId ? (
        <img src={`/images/${styleId}/${imageId}`} alt="" loading="lazy" className="size-full object-cover" />
      ) : (
        <ShirtPicture name={name} className="size-5/6" />
      )}
    </span>
  );
}
