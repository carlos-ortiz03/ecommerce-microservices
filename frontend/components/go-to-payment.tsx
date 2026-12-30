"use client";

import { useEffect } from "react";

// Render this only right after an order was placed. It first removes that mark from the address:
// otherwise the browser's Back button would send the customer straight to the payment page again.
export function GoToPayment({ url }: { url: string }) {
  useEffect(() => {
    const reloadWhenBack = (event: PageTransitionEvent) => {
      if (event.persisted) location.reload();
    };
    window.addEventListener("pageshow", reloadWhenBack);
    history.replaceState(null, "", location.pathname);
    location.assign(url);
    return () => window.removeEventListener("pageshow", reloadWhenBack);
  }, [url]);
  return null;
}
