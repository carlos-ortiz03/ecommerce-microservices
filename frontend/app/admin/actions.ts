"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { addSize, createStyle, updateStock, updateStyle } from "@/lib/admin";
import { parseDetails, parseNewSize, parseNewSizes, parseWholeNumber, textValues, type Values } from "@/lib/admin-forms";
import { isUuid } from "@/lib/cart";
import { describe, describeSave, type Problem } from "@/lib/errors";
import { isSize } from "@/lib/sizes";

// Anyone can call these: every one must go through the gateway with the caller's own token, which decides if they may

// The version must come back with the values it belongs to. Reading a newer one from the page instead
// would let an outdated form overwrite someone else's change.
export type FormState = { values: Values; saved?: boolean; problem?: Problem & { stale?: boolean } };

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
  redirect(`/admin/styles/${id}`);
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
      saved: true,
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
  const version = parseWholeNumber(values.version);
  if (!isUuid(values.productId) || version === null) return { values, problem: BAD_FORM };
  const stock = parseWholeNumber(values.stock);
  if (stock === null) return { values, problem: { message: "The stock must be a whole number, 0 or more." } };
  try {
    const saved = await updateStock(values.productId, stock, version);
    revalidatePath("/admin", "layout");
    return { saved: true, values: { ...values, stock: String(saved.stock), version: String(saved.version) } };
  } catch (error) {
    return { values, problem: describeSave(error) };
  }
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
