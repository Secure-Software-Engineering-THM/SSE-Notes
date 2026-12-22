# Contributing to SSE-Notes

Thank you for your interest in contributing to SSE-Notes! This page describes the ways you can contribute, as well as some of our policies. This should help guide you through your first Issue or PR.

> Even if you can't contribute to our codebase, you can still help SSE-Notes to get better. The easiest way is to open an issue if something isn't working.

All contributors are expected to follow our [Code of Conduct](CODE_OF_CONDUCT.md). To report a security vulnerability, please follow our [Security Policy](SECURITY.md) instead of opening a public issue.

## SSE-Notes's folder structure

| Folder           | Content                                                                           |
| ---------------- | --------------------------------------------------------------------------------- |
| `apps/api/`      | Spring Boot backend written in Java 21 (Gradle, MariaDB, Checkstyle, Spotless).   |
| `apps/web/`      | Web UI written in TypeScript (React, Vite, Oxlint).                               |
| `database/init/` | One-time MariaDB initialization scripts for fresh local Docker volumes.           |
| `docs/adr/`      | Architecture Decision Records (ADRs) documenting key design and security choices. |
| `.github/`       | Issue and PR templates, community guidelines, workflows, and automation config.   |

## Setup Guides

Detailed setup instructions are available in the respective files:

- [DOCKER.md](../DOCKER.md) - Full-stack local development with Docker Compose (recommended; requires no host Java, Gradle, Node.js, or pnpm toolchains)
- [apps/web/README.md](../apps/web/README.md) - Frontend setup and Oxlint notes
- [apps/api/README.md](../apps/api/README.md) - Backend setup, Checkstyle, Spotless, and Gradle commands
- [database/init/README.md](../database/init/README.md) - Details on how MariaDB initialization scripts work
  - In normal circumstances, you do not need to run initialization scripts manually. MariaDB executes scripts in `database/init/` automatically when initializing a fresh `mariadb_data` volume.
  - Later schema changes should use versioned application migrations so they apply to existing databases as well.

## Git Flow and Pull Request Guidelines

Pushing directly to `main` is not allowed (and therefore disabled); this applies to maintainers as well. All changes must go through a Pull Request (PR). If your Pull Request relates to an Issue, make sure to reference it properly in the PR description (e.g. `Closes #123`).

### Branch Naming

- Branch names must match the following pattern: `[0-9a-z\-/]*`
- In simple terms: use **kebab-case**, and slashes (`/`) are allowed to group related branches.

#### Branch name examples

- `feature/add-note-sharing`
- `bugfix/fix-auth-redirect`
- `update/spring-boot-4-2-1`
- `refactor/note-repository`
- `docs/contributing-and-security-guide`

### Code Quality & Tooling

To maintain consistency across the project, please ensure the following tools are used (Node.js `>=24`, `pnpm@12.0.0`, Java 21):

- **Monorepo-wide (root)**
  - Formatting: `pnpm format` (check only: `pnpm format:check`)
  - Linting: `pnpm lint`
  - Testing: `pnpm test`
  - Building: `pnpm build`
- **Java (backend — `apps/api`)**
  - Formatting: `pnpm --filter @SSE-Notes/api format` (Spotless / Google Java Format)
  - Linting: `pnpm --filter @SSE-Notes/api lint` (Checkstyle, `maxErrors = 0`, `maxWarnings = 0`)
  - Full verification: `pnpm --filter @SSE-Notes/api check`
- **TypeScript (frontend — `apps/web`)**
  - Formatting: `pnpm exec oxfmt` (check only: `pnpm exec oxfmt --check`)
  - Linting: `pnpm --filter @SSE-Notes/web lint` (Oxlint `--deny-warnings`)

Run these tools before **every commit**. Commits that only contain formatting or linting changes should be avoided, as they clutter the Git history and may result in unnecessary review overhead.

### Requirements for Merging

The following conditions must be met before a PR can be merged:

- Backend (`apps/api`) and Frontend (`apps/web`) build successfully
- All linters, formatters, and tests pass
- No sensitive data (e.g. API keys, credentials, `.env` files) is included
- Changes are tested where applicable
- Security and dependency review items in the [PR template](pull_request_template.md) are verified (including `pnpm-workspace.yaml` `allowBuilds`, lockfile diffs, `minimumReleaseAge: 1440` cooldown exceptions, and no unreviewed `oxlint-disable*` security suppressions)
- Documentation and ADRs (`docs/adr/`) are updated if needed
- PR includes a clear description of the changes (a template exists)
- The PR has been approved by the minimum required number of human reviewers. Automated or AI-generated reviews (e.g. GitHub Copilot) are not counted.

### Additional Notes

- Keep PRs small and focused; large PRs are harder to review.
- If your change affects the database schema, make sure to include and test the necessary initialization scripts or migrations.
- Reviewers should see it themselves, but explicitly mention breaking changes.
- LF line endings are used across the project (except Windows batch files per [`.editorconfig`](../.editorconfig)). Please configure your Git client and code editor accordingly to avoid unnecessary diffs.
- Please ensure that all files end with a single newline character to maintain consistency and avoid issues with certain tools and platforms.
- English is used for all code comments, documentation, and communication within the project. Even if you are not a native English speaker (none of the core team are), please do your best to write understandable English.
- If you are unsure about something, ask! We are all here to learn and grow together.

## For external contributors

If you would like to implement a new feature, please open an issue (Feature Request) first to discuss its feasibility and design. When you begin working on it, leave a comment or create a Draft Pull Request to prevent duplicate or conflicting work.

For larger or more complex features, opening a Draft Pull Request is acceptable and encouraged to share progress and gather early feedback.
