# Free demo deployment preparation

This configuration prepares DevPilot for the agreed demo stack: a Next.js frontend on Cloudflare Workers, the Spring Boot API on Render, PostgreSQL on Neon, and deployment steps in GitHub Actions. It does not create or deploy any hosted service.

## Safety and cost settings

- The Render Blueprint defines only the API. It does not define or publish the Docker execution worker.
- `DEVPILOT_EXECUTION_ENABLED=false` makes execution submission return HTTP 503 and prevents queued execution work from running in the public demo.
- Render's free web service is used. With no payment method, Render documents that included bandwidth/build usage is enforced by suspending services or builds rather than billing supplementary usage. The free API can sleep, restart, and cold-start; it is suitable for a demo, not production.
- Cloudflare Workers Free currently allows 100,000 requests per day and 10 ms of CPU time per request. Requests beyond free limits fail rather than silently upgrading the account. Check the Worker preview before sharing the demo; server rendering that exceeds the CPU limit will need adjustment.
- Neon Free currently includes 100 compute-hours monthly and 1 GB of storage per project, with no credit card required. Keep the database on the Free plan; do not select a usage-based plan.
- The AI provider key is left blank. AI patch generation remains unavailable until a provider is deliberately configured.
- Secrets are not stored in this repository. Neon connection details and the JWT signing key must be entered as Render environment values during service setup.

## Required service values

When the accounts are ready, create a Neon PostgreSQL database and set the Render Blueprint's required values:

- `SPRING_DATASOURCE_URL`: use Neon's pooled host in JDBC form: `jdbc:postgresql://<pooled-host>/<database>?sslmode=require&channelBinding=require`. For JDBC, the parameter is camel-cased as `channelBinding`.
- `SPRING_DATASOURCE_USERNAME`: Neon database role.
- `SPRING_DATASOURCE_PASSWORD`: Neon database password. Rotate any password that has been shared in chat before using it.
- `JWT_SECRET`: a freshly generated Base64 secret containing at least 32 random bytes.

The API uses Spring's `SPRING_DATASOURCE_*` variables, not `DATABASE_URL`. The PostgreSQL JDBC driver is pinned to 42.7.15 so the required channel-binding option is supported with current security fixes.

The Next.js Worker is configured to call `https://devpilot-api.onrender.com`. The Render service is named `devpilot-api` to match. If Render assigns a different hostname, update `DEVPILOT_API_URL` in `frontend/wrangler.jsonc` before deploying.

## GitHub Actions secrets

The deployment job added to CI will deploy the frontend only when both `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID` repository secrets are configured. It will trigger a Render deploy only when `RENDER_DEPLOY_HOOK_URL` is configured. No credentials are needed for pull requests; missing deploy secrets cause the corresponding deployment step to be skipped.

Create the Render Blueprint and enter the Neon/JWT values before configuring its deploy hook. Do not expose that hook or any service secret in logs or source control.

## Deployment order

1. Create Neon and save its connection values in Render.
2. Create the Render Blueprint from `render.yaml`; confirm it is the Free plan and that no execution worker is created.
3. Set the GitHub Actions secrets for the services being deployed.
4. Push to `main` after reviewing CI and the deployment values.

No hosted service, account, or billing method is created by this repository configuration.
