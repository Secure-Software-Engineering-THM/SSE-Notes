# SSE-Notes

> A security-focused note-taking web application built for the Secure Software Engineering module in WS2627at THM.

We're currently building this project. Stay tuned for updates!

## Development environment

For a complete local environment without installing Java, Gradle, Node.js, or pnpm on your host machine, create an `.env` file based on [`.env.example`](.env.example) and run:

```shell
docker compose up --build
```

Once running:

- **Web UI:** `http://localhost:3000` (Nginx serves the frontend and proxies `/api/` to the backend)
- **Mailpit (local SMTP sink):** `http://localhost:8025`

For full container architecture, volume behavior, and troubleshooting details, see [DOCKER.md](DOCKER.md).

### Host-based workspace development

If you prefer running tools directly on your host (requires Node.js, `pnpm@12.0.0`, and Java 21):

```shell
pnpm install
pnpm dev
```

Common workspace commands from the repository root:

- `pnpm format` / `pnpm format:check` - format or verify repository files (Oxfmt) and Java sources (Spotless)
- `pnpm lint` - run Oxlint (frontend) and Checkstyle (backend)
- `pnpm test` - run workspace tests
- `pnpm build` - build frontend and backend artifacts

## Setup

### Configuration

Copy [`.env.example`](.env.example) to `.env` (never commit `.env`) and replace the placeholder credentials with unique local development passwords:

- `MARIADB_DATABASE` - MariaDB database name (default: `sse_notes`)
- `MARIADB_USER` - MariaDB application user (default: `sse_notes`)
- `MARIADB_PASSWORD` - password for the application database user (change from placeholder)
- `MARIADB_ROOT_PASSWORD` - MariaDB root password (change from placeholder, distinct from `MARIADB_PASSWORD`)

### Reverse proxy & networking

In the local Compose stack ([`compose.yaml`](compose.yaml)), Nginx (`web`) acts as the entry point on `127.0.0.1:3000` and forwards `/api/` requests to `api:8080` over the private Docker bridge network. Neither `api` nor `db` exposes host ports, and Mailpit's SMTP port (`mailpit:1025`) is internal-only with its web UI bound to `127.0.0.1:8025`.

> This local Compose stack provides no TLS termination and is intended for local development and review, not direct production deployment.

### Run & stop

Start or rebuild after source/Dockerfile changes:

```shell
docker compose up --build
```

Stop containers while preserving database data in the `mariadb_data` volume:

```shell
docker compose down
```

Stop containers and **delete** local database data (re-runs scripts in `database/init/` on next startup):

```shell
docker compose down --volumes
```

### Authentication status

Authentication and identity management are currently under development. The backend fails closed by default (all API routes denied) with CSRF protection, Spring Security response headers, and an Argon2id `PasswordEncoder` bean prepared.

## API & Backend

For backend tooling, Checkstyle/Spotless rules, and Gradle commands, refer to [apps/api/README.md](apps/api/README.md). Frontend notes are available in [apps/web/README.md](apps/web/README.md).

## Technology Stack & Architecture Decisions

| Area          | Technology                                                      |
| ------------- | --------------------------------------------------------------- |
| Frontend      | React, TypeScript, Vite, Oxlint (`apps/web`)                    |
| Backend       | Java 21, Spring Boot, Gradle, Checkstyle, Spotless (`apps/api`) |
| Database      | MariaDB 11.4 (`database/init`)                                  |
| Monorepo      | pnpm workspaces (`pnpm@12.0.0`), Turborepo, Oxfmt               |
| Local Runtime | Docker Compose, Nginx, Mailpit                                  |

Detailed rationale and security considerations are documented as Architecture Decision Records under [`docs/adr/`](docs/adr/):

- [ADR 0001 — Turborepo Monorepo Orchestrator](docs/adr/0001-turborepo-monorepo-orchestrator.md)
- [ADR 0002 — pnpm Package Manager](docs/adr/0002-pnpm-package-manager.md)
- [ADR 0003 — Oxlint Static Analysis](docs/adr/0003-oxlint-static-analysis.md)
- [ADR 0004 — Oxfmt Code Formatting](docs/adr/0004-oxfmt-code-formatting.md)
- [ADR 0005 — Checkstyle and Spotless for Java Backend](docs/adr/0005-checkstyle-and-spotless-for-java-backend-quality-checks.md)
- [ADR 0006 — Docker Compose Source-Built Images](docs/adr/0006-docker-compose-source-built-images.md)

## Database Schema

The relational schema and versioned migrations are still being designed; no application tables are created yet. See [database/init/README.md](database/init/README.md) for how MariaDB bootstrap scripts work. An ER diagram will be added here once the persistence model is finalized.

## Contributing & Security

- Read our [Contributing Guide](.github/CONTRIBUTING.md) for branch naming, tooling, and Pull Request requirements.
- Follow our [Code of Conduct](.github/CODE_OF_CONDUCT.md).
- Report security issues privately according to our [Security Policy](.github/SECURITY.md).
