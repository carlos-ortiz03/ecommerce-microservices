# syntax=docker/dockerfile:1
# Build from the repository root: docker compose build frontend
FROM node:26.15.1-alpine3.24 AS build
WORKDIR /build
ENV NEXT_TELEMETRY_DISABLED=1
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY . .
RUN npm run build

FROM node:26.15.1-alpine3.24
WORKDIR /app
ENV NODE_ENV=production NEXT_TELEMETRY_DISABLED=1 HOSTNAME=0.0.0.0 PORT=3001
COPY --from=build /build/.next/standalone ./
COPY --from=build /build/.next/static ./.next/static
USER node
EXPOSE 3001
CMD ["node", "server.js"]
