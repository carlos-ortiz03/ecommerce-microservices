import { Badge } from "@/components/ui/badge";
import type { OrderStatus } from "@/lib/orders";

const LOOK = {
  PENDING: { label: "Pending", variant: "secondary" },
  PAID: { label: "Paid", variant: "default" },
  FAILED: { label: "Failed", variant: "destructive" },
  CANCELLED: { label: "Cancelled", variant: "outline" },
} as const;

export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  const { label, variant } = LOOK[status];
  return <Badge variant={variant}>{label}</Badge>;
}
