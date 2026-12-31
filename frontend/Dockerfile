# syntax=docker/dockerfile:1
# Build from the repository root: docker compose build frontend
FROM node:26.15.1-alpine3.24 AS build
WORKDIR /build
ENV NEXT_TELEMETRY_DISABLED=1
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
# Keep this key the same in every build, or pages opened before a deploy can no longer send their forms
# Never reuse this step's cache for an image to deploy: Docker doesn't notice a new key (--no-cache-filter build)
RUN --mount=type=secret,id=server_actions_key,env=NEXT_SERVER_ACTIONS_ENCRYPTION_KEY npm run build

FROM node:26.15.1-alpine3.24
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 HOSTNAME=0.0.0.0 PORT=3001
COPY --from=build /build/.next/standalone ./
COPY --from=build /build/.next/static ./.next/static
USER node
EXPOSE 3001
CMD ["node", "server.js"]
