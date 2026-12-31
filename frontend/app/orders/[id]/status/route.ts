import { isUuid } from "@/lib/cart";
import { GatewayError } from "@/lib/errors";
import { getOrder } from "@/lib/orders";
import type { OrderProgress } from "@/lib/place-order";

const headers = { "Cache-Control": "no-store" };

export async function GET(_: Request, { params }: RouteContext<"/orders/[id]/status">) {
  const { id } = await params;
  if (!isUuid(id)) return new Response(null, { status: 404, headers });
  try {
    const { status, paymentClientSecret, failureReason } = await getOrder(id);
    return Response.json({ status, paymentClientSecret, failureReason } satisfies OrderProgress, { headers });
  } catch (error) {
    if (!(error instanceof GatewayError)) throw error;
    return new Response(null, { status: error.status, headers });
  }
}
