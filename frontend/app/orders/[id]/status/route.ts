import { isUuid } from "@/lib/cart";
import { GatewayError } from "@/lib/errors";
import { getOrder } from "@/lib/orders";

const headers = { "Cache-Control": "no-store" };

export async function GET(_: Request, { params }: RouteContext<"/orders/[id]/status">) {
  const { id } = await params;
  if (!isUuid(id)) return new Response(null, { status: 404, headers });
  try {
    return Response.json({ status: (await getOrder(id)).status }, { headers });
  } catch (error) {
    if (!(error instanceof GatewayError)) throw error;
    return new Response(null, { status: error.status, headers });
  }
}
