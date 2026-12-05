# DevPilot

DevPilot is an AI-assisted software engineering workspace. A developer connects a GitHub repository, describes an issue or feature, and reviews a proposed, tested patch before a pull request is created.

## Current milestone: Chunk 2 — database foundation

The project is a modular monolith:
- **Backend:** Java 21, Spring Boot 3, Maven
- **Frontend:** Next.js App Router, React, TypeScript
- **Database:** PostgreSQL 16, Flyway migrations, Spring Data JPA
- **Infrastructure:** Docker Compose

Redis, Kafka, vector search, and AI-agent workflows are intentionally deferred until the core application foundation is working.

## Repository layout

```text
devpilot/
├── backend/       Spring Boot API and database migrations
├── frontend/      Next.js web application
├── docker-compose.yml
├── .env.example
└── README.md
```

## Prerequisites

- Java 21
- Maven 3.9+
- Node.js 20+
- npm
- Docker Desktop / Docker Engine with Compose

## Start PostgreSQL

```bash
cp .env.example .env
docker compose up -d postgres
```

The local database listens on localhost:5432. The credentials in `.env.example` are for local development only.

## Run the backend

```bash
cd backend
mvn spring-boot:run
```

Flyway applies versioned migrations at startup. Hibernate validates the mapped schema; it does not create or modify tables.

- Health: `GET http://localhost:8080/api/v1/health`

## Run backend tests

```bash
cd backend
mvn test
```

The database integration test uses Testcontainers and requires Docker. It is configured to skip when Docker is unavailable.

## Run the frontend

```bash
cd frontend
npm install
npm run dev
```

The web application starts on http://localhost:3000.

## Database conventions

- PostgreSQL is the source of truth.
- Every schema change is a new Flyway migration under `backend/src/main/resources/db/migration`.
- Never edit a migration after it has been applied; add a new migration instead.
- Primary keys use UUIDs.
- Timestamps are stored with time zone and application operations use UTC.
- Foreign keys and unique constraints enforce data integrity in the database.
- Hibernate uses `ddl-auto: validate`; schema changes belong in Flyway, not Hibernate auto-DDL.

## Current identity tables

- `users`: account identity, normalized unique email, password hash, display name, and audit timestamps.
- `refresh_tokens`: SHA-256 token hash, owner, expiry, revocation timestamp, and creation timestamp. Raw refresh tokens must never be persisted.

## Engineering principles

1. Keep the first release a modular monolith.
2. Persist workflow state before adding asynchronous orchestration.
3. Treat generated code as untrusted; execution must eventually happen in a constrained isolated environment.
4. Require explicit human approval before publishing a pull request.

## Milestones

- [x] Chunk 1: repository and application bootstrap
- [x] Chunk 2: PostgreSQL schema, Flyway, JPA persistence foundation
- [ ] Chunk 3: identity and authentication
- [ ] Chunk 4: workspaces and membership
- [ ] Chunk 5: GitHub integration
- [ ] Chunk 6: repository intelligence
- [ ] Chunk 7: task lifecycle and agent orchestration
- [ ] Chunk 8: isolated execution and test reporting
- [ ] Chunk 9: human review and pull-request creation
