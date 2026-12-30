const money = new Intl.NumberFormat("en-US", { style: "currency", currency: "USD" });
const time = new Intl.DateTimeFormat("en-US", { dateStyle: "medium", timeStyle: "short", timeZone: "UTC" });

export function formatMoney(amount: number): string {
  return money.format(amount);
}

export function formatTime(iso: string): string {
  return `${time.format(new Date(iso))} UTC`;
}

// Add money in whole cents: 0.1 + 0.2 isn't 0.3 in JavaScript
export function totalOf(lines: { price: number; quantity: number }[]): number {
  return lines.reduce((cents, line) => cents + Math.round(line.price * 100) * line.quantity, 0) / 100;
}

export function formatSize(size: string): string {
  return size === "ONE_SIZE" ? "One size" : size;
}

// Orders placed before sizes existed have none
export function nameWithSize(name: string, size: string | null): string {
  return size && size !== "ONE_SIZE" ? `${name} (${size})` : name;
}
