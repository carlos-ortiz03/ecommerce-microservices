import type { NextConfig } from "next";

const config: NextConfig = {
  // The Docker image needs this: it packs the server with only the packages it uses
  output: "standalone",
  agentRules: false,
  experimental: { agentUpgrade: false },
};

export default config;
