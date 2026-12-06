# DevPilot

DevPilot is an AI-assisted software engineering workspace. A developer connects a GitHub repository, describes an issue or feature, and reviews a proposed, tested patch before a pull request is created.

## Current milestone: Chunk 15 — production deployment and release

The project is a modular monolith:
- **Backend:** Java 21, Spring Boot 3, Maven
- **Frontend:** Next.js App Router, React, TypeScript
- **Database:** PostgreSQL 16, Flyway migrations, Spring Data JPA
- **Authentication:** Spring Security, BCrypt, signed JWT access tokens, rotating opaque refresh tokens

Redis, Kafka, vector search, and AI-agent workflows are intentionally deferred until the core application foundation is working.


## Production deployment

The repository includes production Dockerfiles and `docker-compose.production.yml`. This compose stack runs PostgreSQL, the execution worker, the Spring Boot API, and the Next.js frontend on a private Docker network. Only the frontend is published, bound to host loopback by default (`127.0.0.1:3000)); place a TLS-terminating reverse proxy such as Caddy, Nginx, or a managed HTTPS load balancer in front of it. Do not expose the backend, database, or worker ports publicly.

1. Provision a dedicated Linux VM/host with Docker Engine and the Compose plugin. The execution worker mounts `/var/run/docker.sock` and therefore has host-level Docker control. Do not colocate it with sensitive workloads; for stronger isolation, run the worker on a separate dedicated host and restrict access to the backend.
2. Copy `.env.production.example` to `.env.production`. Set the database password, JWT secret, and runner token. Generate the JWT secret with `openssl rand -base64 32` and the runner token with `openssl rand -hex 32`. Never commit the populated file or share these secrets in chat.
3. GitHub OAuth is optional at startup. Leave its values blank to run without GitHub integration; when ready, configure a GitHub OAuth App with an exact public HTTPS callback URL and set its client ID, secret, callback URL, and a 32-byte Base64 encryption key. Generate the GitHub encryption key with `openssl rand -base64 32`.
4. The LLM API key is optional at startup. Leave `DEVPILOT_LLM_API_KEY` blank for zero-cost mode. The application starts, but AI patch generation is unavailable and returns HTTP 503 until a provider key is configured.
5. Configure DNS and a TLS reverse proxy to forward HTTPS requests to `http://127.0.0.1:3000`. Ensure forwarded host/protocol headers are preserved. Do not terminate TLS at the application container or publish port 3000 directly to the public internet.
6. Start the stack: `docker compose --env-file .env.production -f docker-compose.production.yml up -d --build`.
7. Check service status with `docker compose --env-file .env.production -f docker-compose.production.yml ps`, then verify the public HTTPS site and sign-in flow. Backend actuator health is intentionally not published publicly.
8. Back up the PostgreSQL volume and test restoration before accepting production data. Store backups off-host, encrypt them, and define a retention policy. Rotate OAuth, LLM, runner, and signing secrets through a planned maintenance procedure.

The production compose file does not publish PostgreSQL, backend, or worker ports. The worker is health-checked internally. The frontend runs Next.js standalone output as a non-root user; the backend runs on a Java 21 JRE as a non-root user. CI builds all three container images in addition to running backend, worker, and frontend checks.

**Release gate:** a successful CI build is not a live deployment. Production release still requires operator-provided infrastructure, DNS/TLS, GitHub OAuth configuration, secret injection, a verified database backup/restore, and a real end-to-end smoke test using a test repository. Do not treat placeholder environment values as deployable configuration.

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

## GitHub integration

Create a GitHub OAuth App in GitHub Settings > Developer settings > OAuth Apps. Set its Authorization callback URL to GITHUB_CALLBACK_URL (local default: http://localhost:8080/api/v1/integrations/github/callback). Configure GITHUB_CLIENT_ID, GITHUB_CLIENT_SECRET, and a separate 32-byte Base64 GITHUB_TOKEN_ENCRYPTION_KEY in the backend environment. Generate the encryption key with `openssl rand -base64 32`; never commit real values.

OAuth requests ask for `repo` and `read:user` scopes so DevPilot can inspect private repositories and later create branches and pull requests. GitHub access tokens are encrypted with AES-256-GCM before being stored. OAuth state values are random, hashed before persistence, expire after ten minutes, and are single-use.

- `GET /api/v1/integrations/github/authorize` — authenticated; returns the GitHub authorization URL.
- `GET /api/v1/integrations/github/callback?code=...&state=...` — public OAuth callback; exchanges the code and stores the encrypted token.
- `GET /api/v1/integrations/github/connection` — show the connected GitHub account (never returns the token).
- `DELETE /api/v1/integrations/github/connection` — disconnect the current user's GitHub account.
- `GET /api/v1/integrations/github/repositories` — list up to 100 accessible repositories from GitHub.
- `POST /api/v1/integrations/github/workspaces/{workspaceId}/repositories` — verify a GitHub repository using the connected account, then attach it to a workspace (owner/admin only). Body contains githubRepositoryId.
- `GET /api/v1/integrations/github/workspaces/{workspaceId}/repositories` — list repositories attached to a workspace.
- `DELETE /api/v1/integrations/github/workspaces/{workspaceId}/repositories/{repositoryId}` — detach a repository (owner/admin only).

GitHub OAuth is unavailable until the OAuth App and encryption key are configured. Repository discovery currently returns the first 100 updated repositories; pagination is a follow-up improvement. Disconnecting a GitHub account removes its stored token but does not delete workspace repository records.

## Repository intelligence

Repository indexing uses the GitHub Git Trees API with the connected user's encrypted OAuth token. It records the indexed commit/tree SHA, file paths, blob SHAs, sizes, and inferred languages; it also detects common project tooling and suggests build/test commands from repository markers. No repository code is executed during indexing.

- `POST /api/v1/workspaces/{workspaceId}/repositories/{repositoryId}/intelligence/index` — index the connected repository's default branch (synchronous; returns the analysis).
- `GET /api/v1/workspaces/{workspaceId}/repositories/{repositoryId}/intelligence` — retrieve the latest analysis.
- `GET /api/v1/workspaces/{workspaceId}/repositories/{repositoryId}/intelligence/files` — list up to 200 indexed paths.
- `GET /api/v1/workspaces/{workspaceId}/repositories/{repositoryId}/intelligence/files?q=controller` — search indexed paths by substring.

Indexing requires workspace membership, a connected GitHub account, and a repository already attached to that workspace. Each index run refreshes the stored file index and analysis. Indexing is capped at 10,000 files; the response indicates when GitHub or the cap truncated the tree. Language and framework detection is heuristic and based on file extensions and common marker files, not a full compiler/AST analysis.

Isolated cloning, source-content parsing, semantic embeddings, and execution of build/test commands are deliberately deferred to later milestones. Never execute untrusted repository scripts in the API process.

## Isolated execution worker and AI patch generation

When a task starts, DevPilot loads up to 18 relevant indexed source files from GitHub and asks the configured OpenAI-compatible model for a bounded set of complete file replacements. The source context is capped at 120,000 characters. The backend verifies that the repository has not changed since indexing, then pins the job to the exact indexed commit. The worker fetches that commit, applies the generated patch safely, runs allowlisted build/test commands in disposable Docker containers, and returns a unified diff. A patch moves the task to REVIEW_REQUIRED only when at least one detected validation command exists and all configured commands pass.

Local setup:

1. Copy .env.example to .env.
2. Generate a long random DEVPILOT_RUNNER_TOKEN (for example, openssl rand -hex 32) and put it in .env.
3. Set DEVPILOT_LLM_API_KEY in the backend environment. The default OpenAI-compatible endpoint is https://api.openai.com/v1 and the default model is gpt-4.1-mini. Override DEVPILOT_LLM_BASE_URL and DEVPILOT_LLM_MODEL for another compatible provider.
4. Start PostgreSQL and the worker with docker compose up -d --build.
5. Export the same DEVPILOT_RUNNER_TOKEN in the shell that starts the backend, then run the backend as documented above.

The worker listens only on 127.0.0.1:8090 on the host. Its authenticated API is internal; do not expose it publicly. It mounts the Docker socket and therefore has host-level Docker control. Treat the worker as privileged infrastructure: use a dedicated VM/host for production, protect the runner token, restrict network access, and never run the worker on a machine containing sensitive workloads. Build containers run with no network, a read-only root filesystem, dropped Linux capabilities, no-new-privileges, a non-root user, 1 GiB memory, one CPU, a 256-process limit, a 128 MiB temporary filesystem, and a 15-minute overall execution timeout. Source archives are capped at 250 MiB, generated patches at 30 files / 1 MB, and output is bounded.

- GET http://localhost:8090/health — worker health check.
- GET /api/v1/workspaces/{workspaceId}/tasks/{taskId}/executions — list execution jobs.
- POST /api/v1/workspaces/{workspaceId}/tasks/{taskId}/executions — retry patch generation and validation when the task is still IN_PROGRESS and no execution is active.
- GET /api/v1/workspaces/{workspaceId}/tasks/{taskId}/executions/{executionId} — retrieve logs, exit code, timeout, patch summary, proposed branch name, base commit, and unified diff.

The patch pipeline creates and validates a proposed patch and exposes its diff for human review. The frontend workspace now lists coding tasks and provides a task creation form. The task detail view renders the planning result, event timeline, execution history, latest patch diff, worker stdout/stderr, and actions to start/cancel/retry or approve a task. While a task is PLANNING or IN_PROGRESS, the detail view refreshes task events and execution state every four seconds. Approval calls the backend's explicit approval endpoint; only then does the backend publish the proposed branch and open a GitHub pull request. No repository write occurs during generation or validation. Publishing happens only after an explicit approval request: DevPilot creates Git blobs, a tree and commit from the exact validated base commit, creates the proposed branch, and opens a GitHub pull request. The task is marked COMPLETED only after the pull request has been recorded successfully. If the repository changes after indexing, re-index before starting the task. Containers have no network, so builds that need uncached external dependencies may fail; a controlled dependency proxy is a future improvement. Task cancellation signals the worker to stop its active container.

## Pull requests and workspace analytics

The workspace navigation includes a pull-request list, settings, and usage views.

- `GET /api/v1/workspaces/{workspaceId}/tasks/pull-requests` — list saved pull requests created from approved tasks. Each record links to its source task, repository, branch, target branch, GitHub URL, and creation time.
- Workspace settings use the existing workspace rename, member list/add/remove, current-user profile, and GitHub connection/disconnect APIs. Adding members requires an existing DevPilot account and owner/admin access.
- Usage analytics aggregate saved task, repository, execution, and pull-request records in the frontend. Execution duration and pass/failure counts are recorded; model token counts and provider costs are not currently persisted and are therefore not displayed.



## Security hardening and regression coverage

The execution worker does not use the standard tar extraction helper for repository archives. It validates every archive entry before writing: only regular files and directories are accepted; absolute paths, traversal components, duplicate paths, symbolic links, hard links, device nodes, FIFOs, sparse entries, oversized archives, and truncated file contents are rejected. Extraction writes files individually beneath a resolved temporary root. Regression tests cover traversal, absolute paths, duplicate entries, symlinks, and hard links. The worker remains privileged infrastructure because it controls the host Docker socket; deploy it only on a dedicated, isolated host and never expose its API publicly.

## Task lifecycle and planning

Tasks are scoped to a workspace and one of its connected repositories. A repository must be indexed before a task can be created. The initial planning provider remains deterministic; the patch-generation provider uses a configurable OpenAI-compatible chat completions API and is isolated behind `PatchGenerationProvider`.

- `POST /api/v1/workspaces/{workspaceId}/tasks` — create a task. JSON body: `repositoryId`, `title`, `description`. Returns a structured plan and a `PENDING` task.
- `GET /api/v1/workspaces/{workspaceId}/tasks` — list workspace tasks.
- `GET /api/v1/workspaces/{workspaceId}/tasks/{taskId}` — retrieve a task and its plan.
- `GET /api/v1/workspaces/{workspaceId}/tasks/{taskId}/events` — retrieve chronological task events.
- `POST /api/v1/workspaces/{workspaceId}/tasks/{taskId}/start` — mark a pending task `IN_PROGRESS`, generate a repository-aware patch, and validate it in the isolated worker.
- `POST /api/v1/workspaces/{workspaceId}/tasks/{taskId}/cancel` — cancel a non-terminal task.
- `POST /api/v1/workspaces/{workspaceId}/tasks/{taskId}/approve` — explicitly approve a validated proposal, publish the proposed branch, open a GitHub pull request, and return both the completed task and pull-request details.

Task states are `PENDING`, `PLANNING`, `IN_PROGRESS`, `REVIEW_REQUIRED`, `COMPLETED`, `FAILED`, and `CANCELLED`. Every lifecycle transition is recorded in `task_events`. Only workspace members can access workspace tasks. Task approval cannot skip the `REVIEW_REQUIRED` state. Only the task creator or a workspace owner/admin can approve and publish. Publishing uses the task creator's encrypted GitHub connection and requires the repository's `repo` OAuth scope. The proposed branch is based on the exact commit used for validation; the target is the repository's configured default branch. Repeated approval returns the stored pull-request record instead of intentionally creating another PR. Patch publishing currently supports up to 30 complete file replacements / 1 MB; new files and updates are supported, while file deletions and preservation of executable file modes are not yet implemented. The pull-request record is persisted in Flyway migration V10.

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

Copy `frontend/.env.example` to `frontend/.env.local` and set `DEVPILOT_API_URL` to the backend origin (default `http://localhost:8080`). Then run:

```bash
cd frontend
npm install
npm run dev
```

The web application starts on http://localhost:3000. Sign-in and registration are handled by Next.js route handlers that store access and refresh tokens in HttpOnly, SameSite cookies; the browser never receives the raw tokens. Authenticated API calls pass through a same-origin server-side proxy, which rotates refresh tokens after an expired access token. The initial UI supports account registration/sign-in, workspace creation, GitHub OAuth connection, repository selection, repository indexing, and repository removal. The GitHub OAuth callback currently completes on the backend and returns a JSON confirmation; navigate back to the workspace and refresh after authorizing GitHub.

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
- [x] Chunk 5: GitHub OAuth and workspace repository integration
- [x] Chunk 6: repository tree indexing and stack detection
- [x] Chunk 7: task lifecycle, event history, and planning provider abstraction
- [x] Chunk 8: isolated Docker execution worker, job history, bounded logs, and cancellation
- [x] Chunk 9: AI patch generation, isolated patch application, validation, and review diff
- [x] Chunk 10: approved branch publishing, GitHub pull requests, and human review workflow
- [x] Chunk 11: frontend foundation, authentication, workspace and repository screens
- [ ] Chunk 12: task creation, execution timeline, diff viewer and approval UX
- [ ] Chunk 13: pull-request views, settings and usage/observability screens
- [ ] Chunk 14: end-to-end tests, security hardening and operational reliability
- [ ] Chunk 15: production deployment and release


## GitHub Codespaces (browser-based development)

A Codespaces configuration is included for trying DevPilot without running its services on your personal computer.

1. Open the repository on GitHub and choose **Code → Codespaces → Create codespace on main**.
2. Wait for the Codespace setup to finish. It prepares private development secrets in `.env.production`; that file is ignored by Git and must never be committed.
3. Start the stack in the Codespaces terminal:

   ```bash
   docker compose --env-file .env.production -f docker-compose.production.yml up -d --build
   ```

4. Open the forwarded **3000** port to use the web app. The Codespace must remain running while you use it. Stop the Codespace when finished to conserve the included monthly allowance.

This is a temporary development environment, not always-on hosting. GitHub's included Codespaces quota depends on your account plan and usage; check the Codespaces billing page before starting and do not enable paid overages. The app starts without an AI API key or GitHub OAuth credentials, but AI patch generation and GitHub account linking remain unavailable until those optional integrations are configured.

**Security:** the execution worker uses the Docker socket to launch isolated test containers. Treat this as a personal development environment only; do not use it for untrusted public users or sensitive workloads.
