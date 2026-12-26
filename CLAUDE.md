# CLAUDE.md

E-commerce backend built as microservices. It's a portfolio project to show employers backend skills.
ROADMAP.md is the build plan. Stages 1–6 are the finished project; everything after is optional.

## Stack (decided)
- Java 21 (Amazon Corretto), the latest Spring Boot release from start.spring.io, Maven multi-module (one parent POM, one module per service)
- PostgreSQL (one database per service), Flyway migrations
- Kafka for events between services, Docker Compose for local infrastructure
- Spring Cloud Gateway as the single entry point
- Testing: JUnit 5 and Testcontainers

## Services
| Service | Port | Owns |
|---|---|---|
| gateway | 8080 | routing, later auth and rate limits |
| catalog-service | 8081 | products, prices, stock |
| order-service | 8082 | orders; coordinates checkout through Kafka |
| payment-service | 8083 | payments (fake provider first) |
| notification-service | 8084 | emails/logs triggered by events |

## Rules
- Services never share a database or read another service's tables. They talk over REST or Kafka.
- Keep scope small. No Kubernetes, no WebFlux, no native builds, no services beyond these five.
- Work one stage at a time. Tick ROADMAP.md checkboxes as items are done.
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
- Each service uses a different, deliberately chosen test approach (see ROADMAP.md):
  catalog = JUnit + RestClient, order = REST Assured + Mockito, payment = Cucumber,
  notification = Testcontainers Kafka + Awaitility. Don't standardize them.

## Working with the user
- They're comfortable in existing Spring Boot codebases but haven't set one up from scratch, and they want hands-on practice.
- For setup and new concepts: give steps and short explanations, let them do it, then review what they did.
- Write code directly only when asked, or for repetitive boilerplate.
- Explain only the microservice-specific parts (events, sagas, idempotency, tracing). Skip Spring basics.
- Goal: show backend depth for backend roles.

## Token budget (Pro plan)
- Make small edits in the main chat. Don't run subagents in parallel unless asked.
- Read only the files needed for the current stage.
- Remind the user to run `/clear` when a stage is finished.

## Subagents (`.claude/agents/`, from VoltAgent/awesome-claude-code-subagents)
Installed (from upstream commit bb1ae62, 2026-12-21), each with a "Project constraints" preface added.
Use: `code-reviewer` after each stage, `debugger` for unclear bugs,
`spring-boot-engineer` only for large work, `deployment-engineer` for Stage 6.
`code-reviewer` is review-only (no Write/Edit) and runs on Sonnet; the main session applies fixes.
They're written for enterprise scale; this file decides the scope. Skip their "context manager" step.
