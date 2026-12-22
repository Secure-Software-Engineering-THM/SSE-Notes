# Security Policy

## Supported Versions

Only the latest state on the `main` branch receives security updates. Older commits and feature branches are not supported.

| Version / Branch    | Supported |
| ------------------- | --------- |
| `main` (latest)     | Yes       |
| Older commits / PRs | No        |

## Reporting a Vulnerability

**Please do not report security vulnerabilities, unpatched weaknesses, or leaked credentials through public GitHub issues, pull requests, or discussions.**

Instead, report them privately using one of the following channels:

1. **GitHub Private Vulnerability Reporting (preferred when enabled):** Open a private advisory at `https://github.com/Secure-Software-Engineering-THM/SSE-Notes/security/advisories/new`.
2. **Email:** Send a report to `info@niborblog.de` with the subject prefix `[SECURITY] SSE-Notes: <short summary>`.

### What to Include

To help us triage and resolve the issue quickly, please include:

- Affected component (`apps/api`, `apps/web`, Docker setup, CI/CD, or dependencies)
- Clear steps to reproduce the vulnerability or a minimal proof of concept
- Expected security impact (Confidentiality, Integrity, Availability)
- Relevant commit SHA, branch, or container image digest
- Any suggested fix or mitigation (optional)

## Response and Disclosure Process

- **Acknowledgement:** We aim to acknowledge receipt of your report within **3 business days**.
- **Triage & Assessment:** We aim to confirm the issue and provide an initial severity and remediation assessment within **7 days**.
- **Coordinated Disclosure:** Please give the maintainers reasonable time to develop, verify, and publish a fix before disclosing details publicly.

## Scope and Baseline Context

### In Scope

- Backend application (`apps/api`, Java 21 / Spring Boot)
- Frontend application (`apps/web`, React / TypeScript / Nginx configuration)
- Container definitions and orchestration (`apps/api/Dockerfile`, `apps/web/Dockerfile`, `compose.yaml`)
- Repository automation, dependency policy, and CI/CD configuration (`.github/`, `pnpm-workspace.yaml`)

### Known Local Development Limitations

As documented in [DOCKER.md](../DOCKER.md) and [ADR 0006](../docs/adr/0006-docker-compose-source-built-images.md):

- The local Docker Compose stack has no TLS termination and binds exposed development ports (`3000`, `8025`) to `127.0.0.1` only; it is not a production deployment configuration.
- Mailpit is an unauthenticated local-only SMTP sink restricted to the private Compose network and loopback web UI.
- The backend fails closed by default while authentication and authorization features are being implemented.

### Out of Scope

- Vulnerabilities in third-party hosted services outside this repository
- Denial-of-service attacks against local development setups
- Social engineering or physical attacks

## Supply-Chain and Secure Development Controls

- Workspace dependency hardening in [`pnpm-workspace.yaml`](../pnpm-workspace.yaml) (`minimumReleaseAge: 1440`, `strictDepBuilds: true`, `blockExoticSubdeps: true`, explicit `allowBuilds`)
- Security review checklist in [`pull_request_template.md`](pull_request_template.md)
- Automated formatting, static analysis, dependency auditing, and vulnerability scanning in CI/CD
