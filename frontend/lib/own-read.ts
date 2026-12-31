import { GatewayError } from "./errors.ts";

// A shared read counts against the visitor who started it: never give that visitor's 429 to the others
export async function orOwnRead<T>(shared: Promise<T>, read: () => Promise<T>): Promise<T> {
  try {
    return await shared;
  } catch (error) {
    if (error instanceof GatewayError && error.status === 429) return read();
    throw error;
  }
}
