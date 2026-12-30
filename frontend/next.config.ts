import type { NextConfig } from "next";

const config: NextConfig = {
  // The Docker image needs this: it packs the server with only the packages it uses
  output: "standalone",
  agentRules: false,
  experimental: { agentUpgrade: false },
  poweredByHeader: false,
  // The Content-Security-Policy is in proxy.ts, because it changes with every response
  headers: async () => [
    {
      source: "/:path*",
      headers: [
        { key: "X-Content-Type-Options", value: "nosniff" },
        { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
        { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=()" },
      ],
    },
  ],
};

export default config;
