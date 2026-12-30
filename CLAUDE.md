# CLAUDE.md

Online shirt shop: Spring Boot microservices and a Next.js frontend.

## Stack
- Java 21 (Amazon Corretto), Spring Boot 4.x, Maven multi-module (one parent POM, one module per service)
- PostgreSQL (one database per service), Flyway migrations
- Kafka for events between services, Docker Compose for local infrastructure
- Spring Cloud Gateway as the single entry point
- Testing: JUnit 5 and Testcontainers
- Frontend: Next.js, TypeScript, Tailwind CSS and shadcn/ui in `frontend/` (port 3001)

## Services
| Service | Port | Owns |
|---|---|---|
| gateway | 8080 | routing, token checks, rate limits |
| catalog-service | 8081 | styles (name, price) and their products (one per size, with its own stock); anyone can read them, only admins change them |
| order-service | 8082 | orders; coordinates checkout through Kafka |
| payment-service | 8083 | payments (Stripe in test mode, or the fake provider, which is the default) |
| notification-service | 8084 | emails/logs triggered by events |
| auth-service | 8085 | users, passwords, sign-up, login and tokens (OIDC) |

Shared libraries: `event-contracts` (topics and event payloads) and `messaging` (retries, dead-letter topics, outbox).

## Rules
- Services never share a database or read another service's tables. They talk over REST or Kafka.
- Keep scope small. No Kubernetes, no WebFlux, no native builds, no services beyond these six.
- order-service and payment-service publish events only through the `Outbox`, in the transaction that saves the change.
- Only auth-service issues tokens. The gateway requires one on every route unless `SecurityConfig` lists it as public.
- order-service checks the token itself too. The customer is always the token's subject, never a value from the request.
- The frontend calls only the gateway, and only from its server (`lib/gateway.ts`). Tokens never reach the browser.
- Flyway owns the schema (`ddl-auto=validate`). Never edit an applied migration; add a new one.
- API errors are RFC 7807 ProblemDetails. Client mistakes return 4xx, never 500.
- No explanatory comments. Comment only to state a pattern future code must follow, phrased as a rule.
- Report only results that were actually measured. Never invent numbers.

## Package layout (every service, under `com.carlosortiz.ecommerce.<service>`)
- `model/`: JPA entities, request/response records, other domain types
- `repository/`: Spring Data repositories
- `service/`: business logic and transactions
- `resource/`: REST controllers, named `XxxResource`
- `exception/`: custom exceptions and the `GlobalExceptionHandler`

## Tests
- Unit tests: `src/test/java`, named `*Test`, run by Surefire (`./mvnw test`). No Docker.
- Integration tests: `src/integration-test/java`, named `*IT`, run by Failsafe (`./mvnw verify`). Real infra via Testcontainers.
- Each service uses a different, deliberately chosen test approach:
  catalog = JUnit + RestClient, order = REST Assured + Mockito, payment = Cucumber,
  notification = Testcontainers Kafka + Awaitility, gateway = WireMock routing tests,
  auth = MockMvcTester. Don't standardize them.
- Frontend: unit tests for `lib/` with Node's own test runner (`npm test`).
