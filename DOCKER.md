# Running SSE-Notes with Docker Compose

Docker Compose builds the API and frontend images from this repository's source. Java, Gradle, Node.js, and pnpm are only needed inside the build containers. The frontend build uses the repository root as its context because this project uses pnpm workspaces.

## What Compose builds

| Service   | Build or image source                                            | Purpose                                                                                                                                                                        |
| --------- | ---------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `web`     | `apps/web/Dockerfile`, with the repository root as build context | Checks repository formatting with Oxfmt, lints and builds the pnpm workspace frontend, then serves its static files with Nginx. Nginx forwards `/api/` requests to `api:8080`. |
| `api`     | `apps/api/Dockerfile`, with `apps/api` as build context          | Runs Checkstyle and Spotless, builds the Spring Boot application with the Gradle wrapper, then runs the JAR on a Java runtime image.                                           |
| `db`      | `mariadb:11.4` image                                             | Runs MariaDB and stores its data in the named `mariadb_data` volume.                                                                                                           |
| `mailpit` | `axllent/mailpit:v1.35.1` image                                  | Captures test email sent over SMTP and provides a local web UI to inspect it.                                                                                                  |

The source files are copied into the images during their Docker builds; Compose does not mount the source tree as a runtime volume. The image build also runs the configured formatter and linter checks before producing the application images. After changing application code or a Dockerfile, rebuild with `docker compose up --build`. Use `docker compose build --no-cache` if you intentionally need to rebuild without the build cache. The frontend build context is the repository root so pnpm can see the workspace manifests and lockfile; the API build context is limited to `apps/api` and includes its Checkstyle configuration.

The only persistent volume is `mariadb_data`, which contains database files. `database/init/` is mounted read-only into MariaDB's initialization directory. MariaDB executes SQL files there only when it initializes an empty data directory. The API applies its own Flyway migrations after connecting to MariaDB.

## Start the application

1. Copy `.env.example` to `.env` and replace both example passwords with different local development passwords. Do not commit `.env`.
2. Generate a JWT key with `openssl rand -base64 32` and put it in `AUTH_JWT_SECRET` in `.env`. Keep the key secret.
3. From the repository root, run `docker compose up --build`.
4. Open `http://localhost:3000`.
5. Open `http://localhost:8025` to inspect messages captured by Mailpit.

Compose builds Linux images for the platform selected by Docker Engine. The project is currently intended for the group's x86-64 development systems; no multi-platform build matrix is configured. The database data is stored in the named `mariadb_data` volume and survives container rebuilds. The database and API have no published host ports; services communicate over the private Compose network. Nginx serves the frontend on `127.0.0.1:3000` and forwards `/api/` requests to the API container. Mailpit's web UI is published only on `127.0.0.1:8025`; its SMTP port is available to other Compose services on the private network as `mailpit:1025` and is not published to the host.

Mailpit is a local development SMTP sink. The API sends account verification
and password reset links to `mailpit:1025`. Mailpit captures them for inspection
and does not deliver them externally. Its SMTP service has no authentication
or encryption by default. Keep it on the private Compose network. The web UI
has no authentication configured and is bound to loopback only. No persistent
Mailpit data volume is configured.

The API connects to MariaDB over the private Compose network. SQL scripts added under `database/init/` are executed only when MariaDB initializes an empty data volume. The backend applies versioned Flyway migrations at startup; rebuilding an image does not reset a populated database volume.

## Security baseline status

The API uses short-lived signed JWT access tokens and rotating refresh tokens.
Only explicitly permitted authentication routes are public. The refresh token
is stored in an HttpOnly cookie and protected by CSRF checks. See
`apps/api/AUTHENTICATION.md` for the API contract, token lifetime, key
configuration and revocation limits. Nginx adds baseline security headers to
frontend responses. This local stack has no TLS termination and is not a
production deployment configuration.

Nginx omits query strings and request headers from access logs and applies
per-address limits to authentication endpoints. Login has a stricter limit.
Clients sharing an address share the limit. When adding another reverse proxy,
configure trusted client IP handling before relying on per-address limits.
Other log sources may still contain request details, so never put credentials
in URLs.

## Authentication integration tests

From the repository root, run the isolated tests with

```bash
docker compose -p sse-notes-auth-test -f compose.auth-test.yaml up --build --abort-on-container-exit --exit-code-from api-test
```

The test environment uses a temporary MariaDB database and a private Mailpit
instance to verify token operations and email delivery. Remove the test
containers afterwards with

```bash
docker compose -p sse-notes-auth-test -f compose.auth-test.yaml down
```

## Stop the application

- `docker compose down` stops and removes the containers while keeping database data.
- `docker compose down --volumes` also deletes database data. Use this only when intentionally resetting the local database.

The local stack uses the application's own authentication service. Keycloak
and production TLS termination are not configured in this Compose setup.
