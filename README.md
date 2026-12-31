# E-commerce microservices

An online shirt shop: six small backend services built with Java 21 and Spring Boot 4, and a Next.js frontend. Customers sign up, log in, browse shirts and pay by card. The checkout runs across services through Kafka events.

**[See how it works, with diagrams](https://carlos-ortiz03.github.io/ecommerce-microservices/)**. That page also shows how I would run it in production, and what that would cost. The shop itself isn't hosted anywhere: it runs on your own machine with one command.

![The shop's home page, with six shirts and their prices](docs/shop.png)

## Built with

- **Backend:** Java 21, Spring Boot 4, Spring Cloud Gateway, Kafka, PostgreSQL, Flyway
- **Frontend:** Next.js, TypeScript, Tailwind CSS, shadcn/ui
- **Payments and login:** Stripe (test mode), OpenID Connect, Google sign-in
- **Monitoring:** Prometheus, Loki, Jaeger, Grafana
- **Tests and tools:** JUnit 5, Testcontainers, Docker Compose, GitHub Actions, Terraform

## How it fits together

```mermaid
flowchart TB
    browser[Browser] --> frontend[Frontend<br/>Next.js]
    browser -- login page --> gateway
    frontend --> gateway[Gateway<br/>routes, token checks, rate limits]
    stripe[Stripe] -- webhook --> gateway
    gateway --> auth[auth-service]
    gateway --> catalog[catalog-service]
    gateway --> order[order-service]
    gateway --> payment[payment-service]
    order -- prices --> catalog
    catalog <--> kafka{{Kafka}}
    order <--> kafka
    payment <--> kafka
    kafka --> notification[notification-service]
    payment --> stripe
```

| Service | Port | What it does |
|---|---|---|
| gateway | 8080 | The only entry point: routes requests, checks tokens, limits request rates |
| catalog-service | 8081 | Shirts, prices, sizes and stock |
| order-service | 8082 | Orders and their status |
| payment-service | 8083 | Payments, through Stripe in test mode or a fake provider |
| notification-service | 8084 | Order messages, written to the log instead of sent |
| auth-service | 8085 | Sign-up, login and tokens (OpenID Connect) |

Every service except the gateway has its own PostgreSQL database and never reads another's.

The frontend (`frontend/`, port 3001) calls only the gateway, and only from its server. Login tokens stay in that server's memory; the browser gets an `HttpOnly` session cookie. A Content Security Policy blocks scripts that the shop didn't send itself.

## What happens at checkout

```mermaid
sequenceDiagram
    participant B as Browser
    participant O as order-service
    participant C as catalog-service
    participant P as payment-service
    participant S as Stripe
    B->>O: Place order
    O->>C: Current prices? (REST)
    Note over O: PENDING
    O-)C: OrderCreated
    C-)P: StockReserved
    P->>S: Create payment
    P-)O: PaymentRequired
    O-->>B: Client secret
    B->>S: Card details
    S-)P: Webhook
    P->>S: Really paid?
    P-)O: PaymentSucceeded
    Note over O: PAID
```

The browser's requests go through the frontend and the gateway, which the diagram leaves out. If the stock or the payment is refused, the order becomes `FAILED` and any reserved stock goes back.

## Design decisions

- **Kafka between services:** if payment-service is down, its events wait until it's back. Only the price lookup is a direct call, because an order can't be saved without it.
- **Outbox:** order-service and payment-service save each event in the same transaction as the change it describes, so a crash can't lose it. An event may arrive twice, so consumers handle duplicates.
- **Idempotency keys:** sending the same order twice returns the first one.
- **Payments are confirmed by the server:** with Stripe, an order becomes `PAID` only after payment-service has asked Stripe itself. A signed webhook tells it when to ask, and a scheduled check covers lost webhooks.
- **Own login service:** I built it to learn how OpenID Connect works. For a real shop I would use an existing provider.
- **A different test approach in each service:** a deliberate choice, to use several tools in one project:

| Service | Test approach |
|---|---|
| gateway | WireMock |
| catalog-service | JUnit and RestClient |
| order-service | REST Assured and Mockito |
| payment-service | Cucumber |
| notification-service | Testcontainers Kafka and Awaitility |
| auth-service | MockMvcTester |

## How I would run it in production

This is a design, not something I built or deployed:

- **ECS Fargate** with two instances of each service, in two availability zones behind a load balancer
- **RDS Multi-AZ** for PostgreSQL and **MSK** with three brokers for Kafka
- **A shared Valkey cache** (compatible with Redis) for shirt pages, sessions and rate limit counts, which are in each server's memory today
- **CloudFront** for photos and static files

At AWS list prices from December 30, 2026, that is about $520 a month before traffic, too much for a shop with no customers. The same containers fit on one server for about $55 a month, and [that setup is included](#run-it-on-a-public-server) but not deployed. The [project page](https://carlos-ortiz03.github.io/ecommerce-microservices/#production) compares a checkout in both versions.

## Run it

You need Docker with Compose.

```bash
docker compose up --build --wait
```

Only the gateway takes API requests from outside, at http://localhost:8080. Every address below is reachable only from your own machine.

| Tool | Address |
|---|---|
| Grafana: dashboards, logs, alerts | http://localhost:3000 |
| Jaeger: traces | http://localhost:16686 |
| Prometheus: metrics | http://localhost:9090 |

`docker compose down` stops everything and keeps the data, except the traces in Jaeger. Add `-v` to delete all of it.

**Shop:** open http://localhost:3001. The catalog starts empty, so load some demo shirts first:

```bash
docker compose exec -T postgres psql -U ecommerce -d catalog < docker/demo/shirts.sql
```

To work on the frontend with live reload, stop its container and run it with Node.js 24 or newer:

```bash
docker compose stop frontend
cd frontend
npm ci
npm run dev
```

**Pay with Stripe (optional, test mode only):** by default a fake provider answers immediately and declines orders above $1,000. To pay by card at checkout instead, install the [Stripe CLI](https://docs.stripe.com/stripe-cli), log in with `stripe login`, and keep this running so Stripe's webhooks reach your machine:

```bash
stripe listen --events payment_intent.succeeded,payment_intent.canceled \
  --forward-to localhost:8080/api/payments/webhook
```

Put the signing secret it prints, and both test keys from the Stripe dashboard, in `.env`:

```
PAYMENT_PROVIDER=stripe
STRIPE_SECRET_KEY=sk_test_...
STRIPE_PUBLISHABLE_KEY=pk_test_...
STRIPE_WEBHOOK_SECRET=whsec_...
```

Then run `docker compose up -d payment-service frontend`. The card fields belong to Stripe, so card details never reach this shop. Live keys are refused. Pay with the test card `4242 4242 4242 4242`, any future date and any CVC; `4000 0000 0000 0002` is declined, and `4000 0025 0000 3155` asks for the bank's approval first. An order that isn't paid within 30 minutes fails and its stock goes back.

## Use the API

| Request | Who can use it |
|---|---|
| `GET /api/styles`, `GET /api/styles/{id}`: shirts with their sizes and stock | Anyone |
| `GET /api/products`, `GET /api/products/{id}`: single sizes, which is what an order contains | Anyone |
| `POST /api/styles`, `PUT` and `DELETE /api/styles/{id}`, `POST /api/styles/{id}/sizes` | Admins |
| `PUT /api/styles/{id}/image` (a JPEG or PNG up to 2 MB), `DELETE /api/styles/{id}/image` | Admins |
| `POST /api/products/{id}/stock-changes`: adds or removes stock, needs an `Idempotency-Key` (a UUID) | Admins |
| `PUT /api/products/{id}` (sets the counted stock), `DELETE /api/products/{id}` | Admins |
| `POST /api/users` (sign up) | Anyone |
| `POST /api/orders` (needs an `Idempotency-Key` header) | Logged-in customers |
| `GET /api/orders`, `GET /api/orders/{id}`, `POST /api/orders/{id}/cancel` | The customer who placed the order |
| `POST /api/payments/webhook`: payment results | Stripe, checked by its signature |
| `GET /api/admin/orders`, optionally with `?status=FAILED`: everyone's orders | Admins |

**Sign up:**

```bash
curl -i http://localhost:8080/api/users -H 'Content-Type: application/json' \
  -d '{"email": "ana@example.com", "password": "at least 12 characters"}'
```

**Log in:** use the shop, or any OpenID Connect client with these settings:

| Setting | Value |
|---|---|
| Flow | Authorization code with PKCE (S256) |
| Discovery address | http://localhost:8080/.well-known/openid-configuration |
| Client ID and secret | `web-app` and `web-app-local-secret` (local only), sent as Basic auth |
| Redirect address | http://localhost:3001/api/auth/callback |
| Scope | `openid` |

Send the access token as `Authorization: Bearer <token>`. It lasts 15 minutes.

**Sign in with Google (optional):** the login page shows a Google button once you add your own Google OAuth client. Create one of type "Web application" in the [Google Cloud Console](https://console.cloud.google.com/), with the redirect address `http://localhost:8080/login/oauth2/code/google`, and put its values in a `.env` file next to `docker-compose.yml`:

```
GOOGLE_CLIENT_ID=...
GOOGLE_CLIENT_SECRET=...
```

Then run `docker compose up -d auth-service`. An email that already has a password account can't be taken over by a Google login; that person logs in with their password.

**Make someone an admin:** there is no default admin account. Sign up, run this, then log in again to get a token with the new role. Admins manage shirts, stock and orders at http://localhost:3001/admin:

```bash
docker compose exec postgres psql -U ecommerce -d auth \
  -c "UPDATE users SET role = 'ADMIN' WHERE email = 'ana@example.com'"
```

## Run it on a public server

`docker-compose.prod.yml` changes the setup for a server. Only [Caddy](https://caddyserver.com) is open to the internet: it gets the HTTPS certificates and passes requests to the shop and the gateway. Metrics have their own private port, and the databases, Kafka and the monitoring tools can't be reached from outside.

Point two domain names at the server and put these in `.env`. If one is missing, nothing starts:

```
SHOP_DOMAIN=shop.example.com
API_DOMAIN=api.example.com
POSTGRES_PASSWORD=...
WEB_APP_CLIENT_SECRET=...
GRAFANA_PASSWORD=...
NEXT_SERVER_ACTIONS_ENCRYPTION_KEY=...   # from: openssl rand -base64 32
```

Keep the last one the same in every build, or pages that were open before an update stop working. If you do change it, rebuild the frontend with `--no-cache`.

```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build --wait
```

Restarting the frontend logs everyone out, because sessions are kept in its memory.

### The server in Terraform

`terraform/main.tf` describes one AWS server for this setup: an ARM machine with Docker and an encrypted disk, a network with only ports 80 and 443 open, and a budget that stops the server at a monthly limit. It has been validated but not deployed. To check it yourself, without an AWS account:

```bash
cd terraform
terraform init -backend=false
terraform validate
```

## Run the tests

You need Java 21. The integration tests also need Docker, because they start real databases and Kafka.

```bash
./mvnw test     # unit tests only
./mvnw verify   # unit and integration tests
```

The frontend has unit tests, run with `npm test` in `frontend/`.
