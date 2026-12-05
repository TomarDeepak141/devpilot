# DevPilot

DevPilot is an AI-assisted software engineering workspace. A developer connects a GitHub repository, describes an issue or feature, and reviews a proposed, tested patch before a pull request is created.

## Current milestone: Chunk 3 — identity and authentication

The project is a modular monolith:
- **Backend:** Java 21, Spring Boot 3, Maven
- **Frontend:** Next.js App Router, React, TypeScript
- **Database:** PostgreSQL 16, Flyway migrations, Spring Data JPA
- **Authentication:** Spring Security, BCrypt, signed JWT access tokens, rotating opaque refresh tokens

Redis, Kafka, vector search, and AI-agent workflows are intentionally deferred until the core application foundation is working.

## Prerequisites

- Java 21
- Maven 3.9+
- Node.js 20+
- npm
- Docker Desktop / Docker Engine with Compose

## Start PostgreSQL

```bash
docker compose up -d postgres
```

Local database defaults are for development only.

## Configure the JWT signing key

Generate a private key (do not commit it):

```bash
openssl rand -base64 32
```

Set the output as `JWT_SECRET` in the environment where the backend runs. The application intentionally has no hard-coded JWT signing key and will not start without one.

PowerShell example:

```powershell
$env:JWT_SECRET = "<generated-base64-key>"
```

Bash example:

```bash
export JWT_SECRET="<generated-base64-key>"
```

## Run the backend

```bash
cd backend
mvn spring-boot:run
```

Flyway applies versioned migrations at startup. Hibernate validates the mapped schema; it does not create or modify tables.

- Health: `GET http://localhost:8080/api/v1/health`

## Workspace API

All workspace endpoints require a valid access token. A user who creates a workspace becomes its `OWNER` and is automatically added to its membership list.

- `POST /api/v1/workspaces` — create a workspace with a JSON `name`.
- `GET /api/v1/workspaces` — list the authenticated user's workspaces.
- `GET /api/v1/workspaces/{workspaceId}` — view a workspace if you are a member.
- `PUT /api/v1/workspaces/{workspaceId}` — rename a workspace (owner/admin only).
- `GET /api/v1/workspaces/{workspaceId}/members` — list workspace members.
- `POST /api/v1/workspaces/{workspaceId}/members` — add an already-registered DevPilot user by email (owner/admin only).
- `DELETE /api/v1/workspaces/{workspaceId}/members/{memberId}` — remove a non-owner member (owner/admin only).

Workspace membership is checked on every workspace-scoped request. Non-members receive a not-found response to avoid disclosing workspace existence. Invitations and role-management UI are deferred; member addition currently requires an existing DevPilot account.

## Authentication API

All request and response bodies are JSON.

### Register

`POST /api/v1/auth/register`

```json
{
  "email": "developer@example.com",
  "displayName": "Developer",
  "password": "a-long-unique-password"
}
```

### Login

`POST /api/v1/auth/login`

```json
{
  "email": "developer@example.com",
  "password": "a-long-unique-password"
}
```

### Refresh

`POST /api/v1/auth/refresh`

```json
{
  "refreshToken": "<refresh-token>"
}
```

Refresh tokens are single-use: a successful refresh revokes the presented token and returns a replacement pair.

### Logout

`POST /api/v1/auth/logout`

```json
{
  "refreshToken": "<refresh-token>"
}
```

Logout revokes the refresh token. Access tokens are short-lived (15 minutes); a revoked refresh token cannot be used to mint another access token.

### Authenticated requests

Send the access token as:

`Authorization: Bearer <access-token>`

The API returns the token pair and a safe user profile; password hashes are never serialized.

## Security notes

- Passwords are hashed with BCrypt; raw passwords are never persisted.
- Passwords must be 12–72 UTF-8 bytes to stay within BCrypt's input limit.
- Access tokens are HMAC-SHA256 signed with a secret supplied through the environment.
- Refresh tokens are random opaque values; only their SHA-256 hashes are stored.
- Refresh-token rotation is transactional and locks the token row to prevent concurrent reuse.
- Authentication is stateless. The auth endpoints and health endpoint are public; other API routes require a valid access token.
- Use HTTPS and a secret manager in deployed environments. Do not use the local database password in production.

## Run backend tests

```bash
cd backend
mvn test
```

The PostgreSQL integration tests use Testcontainers and require Docker. They are configured to skip when Docker is unavailable.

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

## Milestones

- [x] Chunk 1: repository and application bootstrap
- [x] Chunk 2: PostgreSQL schema, Flyway, JPA persistence foundation
- [x] Chunk 3: identity and authentication implementation
- [x] Chunk 4: workspace and membership API foundation
- [ ] Chunk 5: GitHub integration
- [ ] Chunk 6: repository intelligence
- [ ] Chunk 7: task lifecycle and agent orchestration
- [ ] Chunk 8: isolated execution and test reporting
- [ ] Chunk 9: human review and pull-request creation
