# Roadmap

## Stage 0 — Tools
- [ ] JDK 21 (Amazon Corretto), Maven, Docker Desktop installed and verified
- [ ] `git init`, `.gitignore`, first commit

## Stage 1 — Foundation: catalog-service
- [ ] Parent POM (multi-module) + catalog-service from start.spring.io
- [ ] docker-compose.yml with Postgres
- [ ] Product entity, Flyway migration, REST CRUD (`/api/products`)
- [ ] Validation + global error handler (RFC 7807 ProblemDetail)
- [ ] Actuator health endpoint
- [ ] Integration test with Testcontainers

## Stage 2 — order-service + gateway
- [ ] order-service with its own database; create/get orders
- [ ] Order stores a price snapshot fetched from catalog (REST client, timeout)
- [ ] Gateway routes `/api/products/**` and `/api/orders/**`
- [ ] Order status as a state machine: PENDING → PAID / FAILED / CANCELLED

## Stage 3 — Checkout over Kafka (choreography saga)
- [ ] Kafka in Compose; shared event contracts module
- [ ] order-service publishes `OrderCreated`
- [ ] payment-service charges the fake provider, publishes `PaymentSucceeded` / `PaymentFailed`
- [ ] order-service updates status; catalog reserves/releases stock
- [ ] Idempotency key on checkout requests

## Stage 4 — Reliability
- [ ] Transactional outbox in order-service and payment-service
- [ ] Idempotent consumers (processed-event table)
- [ ] Retries with backoff + dead-letter topics
- [ ] notification-service consumes events and logs/sends a fake email
- [ ] Resilience4j circuit breaker on the order→catalog call

## Stage 5 — Observability
- [ ] Structured JSON logs with traceId/spanId in every service
- [ ] Distributed tracing (Micrometer Tracing → OpenTelemetry → Jaeger or Zipkin)
- [ ] Metrics to Prometheus, one Grafana dashboard
- [ ] Correlation ID carried through Kafka headers

## Stage 6 — Production polish
- [ ] Dockerfile per service; whole system runs with `docker compose up`
- [ ] GitHub Actions: build + test on push
- [ ] Gateway auth (JWT) and rate limiting
- [ ] README: architecture diagram, checkout sequence diagram, how to run, design decisions

## Extras (only after Stage 6)
- [ ] Stripe test mode behind the payment provider interface
- [ ] Frontend
- [ ] Load test with k6 (report measured numbers only)
