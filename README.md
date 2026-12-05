# DevPilot

DevPilot is an AI-assisted software engineering workspace. A developer connects a GitHub repository, describes an issue or feature, and reviews a proposed, tested patch before a pull request is created.

## Current milestone: Chunk 1 — project foundation

This repository starts as a modular monolith with:
- **Backend:** Java 21, Spring Boot 3, Maven
- **Frontend:** Next.js App Router, React, TypeScript
- **Infrastructure:** PostgreSQL 16 and Docker Compose

Redis, Kafka, vector search, and AI-agent workflows are intentionally deferred until the core application foundation is working.

## Repository layout

```text
devpilot/
├── backend/       Spring Boot API
├── frontend/      Next.js web application
├── docker-compose.yml
├── .env.example
└── README.md
```

## Prerequisites

- Java 21
- Maven 3.9+ (or use the Maven wrapper when added)
- Node.js 20+
- npm
- Docker Desktop / Docker Engine with Compose

## Run PostgreSQL

```bash
cp .env.example .env
docker compose up -d postgres
```

The database is available on localhost:5432. Defaults are for local development only; change them before using any shared environment.

## Run the backend

```bash
cd backend
mvn spring-boot:run
```

The API starts on http://localhost:8080.

- Health: `GET http://localhost:8080/api/v1/health`

## Run the frontend

```bash
cd frontend
npm install
npm run dev
```

The web application starts on http://localhost:3000.

## Configuration

Copy `.env.example` to `.env` for Docker Compose. The frontend uses `NEXT_PUBLIC_API_BASE_URL` (defaults to `http://localhost:8080/api/v1`). Backend database settings can be overridden with Spring environment variables; see `backend/src/main/resources/application.yml`.

## Engineering principles

1. Keep the first release a modular monolith.
2. PostgreSQL is the source of truth.
3. Persist workflow state before adding asynchronous orchestration.
4. Treat generated code as untrusted; execution must eventually happen in a constrained isolated environment.
5. Require explicit human approval before publishing a pull request.

## Milestones

- [x] Chunk 1: repository and application bootstrap
- [ ] Chunk 2: PostgreSQL schema and Flyway migrations
- [ ] Chunk 3: identity and authentication
- [ ] Chunk 4: workspaces and membership
- [ ] Chunk 5: GitHub integration
- [ ] Chunk 6: repository intelligence
- [ ] Chunk 7: task lifecycle and agent orchestration
- [ ] Chunk 8: isolated execution and test reporting
- [ ] Chunk 9: human review and pull-request creation
