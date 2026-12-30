// Always send a returnTo value through here: otherwise a link could log someone in and send them to another website
export function safeReturnTo(value: string | null | undefined, appUrl: string): string {
  if (!value?.startsWith("/")) return "/";
  try {
    const url = new URL(value, appUrl);
    const path = url.pathname + url.search;
    // Check the result too: "/..//evil.example" turns into "//evil.example", which browsers read as another website
    return url.origin === new URL(appUrl).origin && !path.startsWith("//") ? path : "/";
  } catch {
    return "/";
  }
}
