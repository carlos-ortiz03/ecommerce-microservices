// Must not call the gateway: this says whether the frontend itself runs
export function GET() {
  return Response.json({ status: "UP" });
}
