import { ImageResponse } from "next/og";
import type { GatewayImage } from "@/lib/gateway";
import { ShirtPicture } from "./shirt-picture";

export const PREVIEW_SIZE = { width: 1200, height: 630 };

type Preview = { picture: string; photo?: GatewayImage | null; title: string; detail: string };

export function previewImage({ picture, photo, title, detail }: Preview) {
  return new ImageResponse(
    <div style={{ width: "100%", height: "100%", display: "flex", alignItems: "center", background: "#ffffff" }}>
      <div style={{ width: 520, height: "100%", display: "flex", alignItems: "center", justifyContent: "center", background: "#ecebe8" }}>
        {photo ? (
          <img src={dataUrl(photo)} alt="" width={520} height={630} style={{ objectFit: "cover" }} />
        ) : (
          <ShirtPicture name={picture} size={440} />
        )}
      </div>
      <div style={{ flex: 1, display: "flex", flexDirection: "column", padding: 60, color: "#18181b" }}>
        <div style={{ fontSize: 30, color: "#71717a" }}>Shirt Shop</div>
        <div style={{ fontSize: 60, marginTop: 16, lineHeight: 1.15 }}>{title}</div>
        <div style={{ fontSize: 40, marginTop: 24 }}>{detail}</div>
      </div>
    </div>,
    PREVIEW_SIZE,
  );
}

function dataUrl({ content, type }: GatewayImage): string {
  return `data:${type};base64,${Buffer.from(content).toString("base64")}`;
}
