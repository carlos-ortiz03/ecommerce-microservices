"use client";

import { useEffect, useRef, useState } from "react";
import { Input } from "@/components/ui/input";
import { fitInside } from "@/lib/photo";

// Redraws the chosen photo before it is sent: smaller, and without hidden data such as where it was taken
export function PhotoInput({ required }: { required?: boolean }) {
  const input = useRef<HTMLInputElement>(null);
  const prepared = useRef<File | null>(null);
  const [preview, setPreview] = useState<string | null>(null);
  const [message, setMessage] = useState("");

  // React empties the form after every action, also a failed one: put the photo back, or a retry is sent without it
  useEffect(() => {
    const form = input.current?.form;
    const restore = () => queueMicrotask(() => input.current && prepared.current && fill(input.current, prepared.current));
    form?.addEventListener("reset", restore);
    return () => form?.removeEventListener("reset", restore);
  }, []);

  async function prepare(field: HTMLInputElement) {
    const file = field.files?.[0];
    prepared.current = null;
    setPreview(null);
    setMessage("");
    field.setCustomValidity("");
    if (!file) return;
    field.setCustomValidity("The photo is still being prepared.");
    try {
      const photo = await redraw(file);
      if (field.files?.[0] !== file) return;
      prepared.current = photo.file;
      fill(field, photo.file);
      setPreview(photo.preview);
    } catch {
      if (field.files?.[0] !== file) return;
      field.value = "";
      setMessage("This file can't be read as a photo. Use a JPEG, PNG or WebP file.");
    }
    field.setCustomValidity("");
  }

  return (
    <div className="space-y-3">
      <Input
        ref={input}
        id="photo"
        name="photo"
        type="file"
        accept="image/jpeg,image/png,image/webp"
        required={required}
        onChange={(event) => prepare(event.currentTarget)}
      />
      <p role="status" className="text-sm text-destructive empty:hidden">
        {message}
      </p>
      {preview && <img src={preview} alt="The photo you chose" className="size-40 rounded-lg object-cover" />}
    </div>
  );
}

function fill(field: HTMLInputElement, file: File) {
  const files = new DataTransfer();
  files.items.add(file);
  field.files = files.files;
}

async function redraw(file: File): Promise<{ file: File; preview: string }> {
  const source = await createImageBitmap(file);
  const canvas = document.createElement("canvas");
  Object.assign(canvas, fitInside(source.width, source.height));
  const context = canvas.getContext("2d");
  if (!context) throw new Error("No canvas");
  // JPEG has no transparency: without this, see-through areas turn black
  context.fillStyle = "#ecebe8";
  context.fillRect(0, 0, canvas.width, canvas.height);
  context.drawImage(source, 0, 0, canvas.width, canvas.height);
  source.close();
  const blob = await new Promise<Blob | null>((done) => canvas.toBlob(done, "image/jpeg", 0.85));
  if (!blob) throw new Error("The photo could not be saved");
  return { file: new File([blob], "photo.jpg", { type: "image/jpeg" }), preview: canvas.toDataURL("image/jpeg", 0.7) };
}
