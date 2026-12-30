import { cookies } from "next/headers";
import { type NextRequest, NextResponse } from "next/server";
import { finishLogin, type PendingLogin } from "@/lib/auth";
import { APP_URL } from "@/lib/config";
import { safeReturnTo } from "@/lib/return-to";
import { startSession } from "@/lib/session";

export async function GET(request: NextRequest) {
  const jar = await cookies();
  const saved = jar.get("shop_login")?.value;
  jar.delete("shop_login");
  try {
    const pending: PendingLogin = JSON.parse(saved ?? "");
    await startSession(await finishLogin(request.nextUrl.search, pending));
    return NextResponse.redirect(new URL(safeReturnTo(pending.returnTo, APP_URL), APP_URL));
  } catch (error) {
    // Never log the request address here: it contains the one-time code
    console.error("Login failed:", error instanceof Error ? error.message : "unknown error");
    return NextResponse.redirect(new URL("/?login=failed", APP_URL));
  }
}
