// Catch only this and let every other error through: Next.js uses thrown errors internally
export class GatewayError extends Error {
  readonly status: number;
  readonly fields: Record<string, string>;

  constructor(status: number, detail: string, fields: Record<string, string> = {}, options?: ErrorOptions) {
    super(detail, options);
    this.name = "GatewayError";
    this.status = status;
    this.fields = fields;
  }
}

export type Problem = { message: string; loginNeeded?: boolean };

export function describe(error: unknown): Problem {
  if (!(error instanceof GatewayError)) throw error;
  if (error.status === 401) {
    return { message: "Log in to continue.", loginNeeded: true };
  }
  if (error.status === 429) {
    return { message: `${error.message}.` };
  }
  if (error.status >= 502 && error.status <= 504) {
    return { message: "This part of the shop is unavailable right now. Try again in a moment." };
  }
  if (error.status >= 500) {
    return { message: "Something went wrong on our side. Try again in a moment." };
  }
  const fields = Object.entries(error.fields).map(([field, message]) => `${field} ${message}`);
  return { message: `${fields.length > 0 ? fields.join(", ") : error.message}.` };
}

// Use this only for saves that send a version: elsewhere a 409 has other causes, such as a SKU already in use
export function describeSave(error: unknown): Problem & { stale?: boolean } {
  if (error instanceof GatewayError && error.status === 409) {
    return { message: "This changed after you opened it, so nothing was saved.", stale: true };
  }
  return describe(error);
}

export function describeCheckout(error: unknown): Problem {
  const problem = describe(error);
  if (error instanceof GatewayError && error.status === 422) {
    return { message: "A shirt in your cart is no longer sold. Remove it and try again." };
  }
  if (error instanceof GatewayError && error.status >= 500) {
    return { message: `${problem.message} Trying again is safe: you can't be charged twice for this cart.` };
  }
  return problem;
}
