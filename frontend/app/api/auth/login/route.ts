import { cookies } from "next/headers";
import { type NextRequest, NextResponse } from "next/server";
import { startLogin } from "@/lib/auth";
import { APP_URL, COOKIE_OPTIONS } from "@/lib/config";
import { safeReturnTo } from "@/lib/return-to";

export async function GET(request: NextRequest) {
  const { url, pending } = await startLogin(safeReturnTo(request.nextUrl.searchParams.get("returnTo"), APP_URL));
  (await cookies()).set("shop_login", JSON.stringify(pending), { ...COOKIE_OPTIONS, maxAge: 600 });
  return NextResponse.redirect(url);
}
