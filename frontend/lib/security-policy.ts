type Options = { nonce: string; appUrl: string; authIssuer: string; development: boolean };

// Only scripts carrying this response's nonce run, so an injected script does nothing
export function securityPolicy({ nonce, appUrl, authIssuer, development }: Options): string {
  return [
    "default-src 'self'",
    `script-src 'self' 'nonce-${nonce}' 'strict-dynamic'${development ? " 'unsafe-eval'" : ""}`,
    "style-src 'self' 'unsafe-inline'",
    "img-src 'self' data:",
    // Stripe's card fields and the bank's check are frames, so this shop's own code can't read them
    "connect-src 'self' https://api.stripe.com",
    "frame-src https://js.stripe.com https://*.js.stripe.com https://hooks.stripe.com",
    "object-src 'none'",
    "base-uri 'none'",
    // Logging out is a form whose answer redirects to auth-service, and browsers check redirects too
    `form-action 'self' ${new URL(authIssuer).origin}`,
    "frame-ancestors 'none'",
    ...(appUrl.startsWith("https:") ? ["upgrade-insecure-requests"] : []),
  ].join("; ");
}
