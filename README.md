# E-commerce microservices

An online shirt shop: six small backend services built with Java 21 and Spring Boot 4, and a Next.js frontend. Customers sign up, log in, browse products and place orders. The checkout runs across services through Kafka events.

## Services

| Service | Port | What it does |
|---|---|---|
| gateway | 8080 | The only entry point: routes requests, checks tokens, limits request rates |
| catalog-service | 8081 | Shirts, prices, sizes and stock |
| order-service | 8082 | Orders and their status |
| payment-service | 8083 | Payments, through Stripe in test mode or a fake provider |
| notification-service | 8084 | Notifications triggered by events |
| auth-service | 8085 | Sign-up, login and tokens (OpenID Connect) |

The frontend (`frontend/`, port 3001) calls only the gateway, and only from its server. Login tokens stay in that server's memory; the browser gets an `HttpOnly` session cookie. A Content Security Policy blocks scripts that the shop didn't send itself. Pages are rendered on the server, and each shirt has its own page with a link preview.

Each service has its own PostgreSQL database and never reads another's.

**Checkout:** order-service saves the order as `PENDING`, catalog-service reserves the stock, payment-service takes the payment, and the order becomes `PAID`. If the stock or the payment is refused, it becomes `FAILED` and any reserved stock goes back.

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
```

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
