// Only test keys may reach the browser: this also stops a secret key that was saved under the wrong name
export function testPublishableKey(key: string | undefined): string | null {
  return key?.startsWith("pk_test_") ? key : null;
}
