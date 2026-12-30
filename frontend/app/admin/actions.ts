"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { addSize, changeStock, createStyle, deletePhoto, replacePhoto, updateStyle } from "@/lib/admin";
import { parseDetails, parseNewSize, parseNewSizes, parseStockChange, parseWholeNumber, textValues, type Values } from "@/lib/admin-forms";
import { isUuid } from "@/lib/cart";
import { describe, describeSave, GatewayError, type Problem } from "@/lib/errors";
import { isSize } from "@/lib/sizes";

// Anyone can call these: every one must go through the gateway with the caller's own token, which decides if they may

// The version must come back with the values it belongs to. Reading a newer one from the page instead
// would let an outdated form overwrite someone else's change.
export type FormState = { values: Values; saved?: string; problem?: Problem & { stale?: boolean } };

const BAD_FORM: Problem = { message: "This form is incomplete. Reload the page and try again." };

export async function createShirt(_: FormState, form: FormData): Promise<FormState> {
  const values = textValues(form);
  const details = parseDetails(values);
  if ("message" in details) return { values, problem: details };
  const sizes = parseNewSizes(values);
  if ("message" in sizes) return { values, problem: sizes };
  let id: string;
  try {
    ({ id } = await createStyle({ ...details.value, sizes: sizes.value }));
  } catch (error) {
    return { values, problem: describe(error) };
  }
  const photo = photoIn(form);
  // The shirt exists by now: send the admin to it even if its photo fails, or a retry would add it twice
  const failed = photo ? await replacePhoto(id, photo).then(() => false, () => true) : false;
  redirect(`/admin/styles/${id}${failed ? "?photo=failed" : ""}`);
}

export async function saveShirt(_: FormState, form: FormData): Promise<FormState> {
  const values = textValues(form);
  const version = parseWholeNumber(values.version);
  if (!isUuid(values.id) || version === null) return { values, problem: BAD_FORM };
  const details = parseDetails(values);
  if ("message" in details) return { values, problem: details };
  try {
    const saved = await updateStyle(values.id, { ...details.value, version });
    revalidatePath("/admin", "layout");
    return {
      saved: "Saved",
      values: {
        ...values,
        name: saved.name,
        description: saved.description ?? "",
        price: saved.price.toFixed(2),
        version: String(saved.version),
      },
    };
  } catch (error) {
    return { values, problem: describeSave(error) };
  }
}

export async function saveStock(_: FormState, form: FormData): Promise<FormState> {
  const values = textValues(form);
  if (!isUuid(values.productId) || !isUuid(values.key)) return { values, problem: BAD_FORM };
  const change = parseStockChange(values.amount, values.direction);
  if ("message" in change) return { values, problem: change };
  try {
    await changeStock(values.productId, change.value, values.key);
  } catch (error) {
    if (error instanceof GatewayError && error.status === 409) {
      return { values, problem: { message: "An earlier change from this form was already saved.", stale: true } };
    }
    // Refused because the stock is lower than the page shows: show the current one
    if (error instanceof GatewayError && error.status === 422) revalidatePath("/admin", "layout");
    return { values, problem: describe(error) };
  }
  revalidatePath("/admin", "layout");
  const saved = change.value > 0 ? `Added ${change.value}` : `Removed ${-change.value}`;
  return { saved, values: { key: crypto.randomUUID() } };
}

export async function savePhoto(_: FormState, form: FormData): Promise<FormState> {
  const values = textValues(form);
  const photo = photoIn(form);
  if (!isUuid(values.styleId)) return { values, problem: BAD_FORM };
  if (!photo) return { values, problem: { message: "Choose a photo first." } };
  return changePhoto(values, () => replacePhoto(values.styleId, photo));
}

export async function removePhoto(_: FormState, form: FormData): Promise<FormState> {
  const values = textValues(form);
  if (!isUuid(values.styleId)) return { values, problem: BAD_FORM };
  return changePhoto(values, () => deletePhoto(values.styleId));
}

async function changePhoto(values: Values, change: () => Promise<unknown>): Promise<FormState> {
  try {
    await change();
  } catch (error) {
    return { values, problem: describe(error) };
  }
  revalidatePath("/admin", "layout");
  return { values, saved: "Saved" };
}

function photoIn(form: FormData): File | null {
  const photo = form.get("photo");
  return photo instanceof File && photo.size > 0 ? photo : null;
}

export async function addShirtSize(_: FormState, form: FormData): Promise<FormState> {
  const values = textValues(form);
  if (!isUuid(values.styleId) || !isSize(values.size)) return { values, problem: BAD_FORM };
  const size = parseNewSize(values.size, values.sku, values.stock);
  if ("message" in size) return { values, problem: size };
  try {
    await addSize(values.styleId, size.value);
  } catch (error) {
    return { values, problem: describe(error) };
  }
  revalidatePath("/admin", "layout");
  return { values };
}
