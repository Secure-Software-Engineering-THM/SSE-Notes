# ADR 0004: Use Oxfmt for Repository-Wide Code Formatting

- **Status:** Accepted
- **Date:** 2026-12-01
- **Context:** Repository Tooling, Frontend (`apps/web`), Configuration & Docs (`JSON`/`YAML`/`Markdown`), CI/CD (complementary to [ADR 0001](0001-turborepo-monorepo-orchestrator.md), [ADR 0002](0002-pnpm-package-manager.md), and [ADR 0003](0003-oxlint-static-analysis.md))

## Context and Problem Statement

In [ADR 0003](0003-oxlint-static-analysis.md), static code analysis (`oxlint`) was deliberately separated from code formatting. Without an automated, CI-enforced formatter across the repository (`apps/web`, root configuration files, and documentation), pull requests accumulate inconsistent style and noisy formatting diffs, which degrades code review clarity and increases the risk of overlooking subtle security defects. Additionally, the polyglot monorepo contains Java/Spring Boot code in `apps/api`, raising the question of whether formatting should be handled uniformly or split cleanly along ecosystem boundaries.

The core question is: **Should the repository adopt Oxfmt or Prettier for repository-wide code formatting and CI verification, and how should backend Java formatting in `apps/api` be bounded?**

## Considered Options

1. **Oxfmt** – Rust-based, Prettier-compatible standalone formatter from the Oxc ecosystem (matching Vite 8 and Oxlint), supporting JS/TS/JSX/TSX, CSS/SCSS, HTML, JSON/JSONC, YAML, TOML, and Markdown without requiring third-party Prettier plugins.
2. **Prettier** – Established Node.js code formatter supporting web/config formats natively and extensible via third-party community plugins (e.g., `prettier-plugin-java`, `prettier-plugin-tailwindcss`, `prettier-plugin-toml`).

## Decision

Chosen option: **Oxfmt** (configured at the repository root via `.oxfmtrc.jsonc` / `.oxfmtrc.json`, with root scripts `format` and `format:check` executing `oxfmt --check` as a mandatory CI gate).

- **Scope:** Oxfmt formats all JavaScript/TypeScript/React (`apps/web`), stylesheets, root/workspace configuration files (`JSON`, `YAML`, `TOML`), and Markdown documentation (`docs/adr/**`).
- **Backend Boundary (`apps/api`):** Java source files (`apps/api/**/*.java`) are explicitly excluded from Oxfmt. Rather than introducing a third-party npm plugin (`prettier-plugin-java`), Java formatting in `apps/api` will be handled natively within Gradle (e.g., Spotless with Google/Palantir Java Format) if/when backend formatting enforcement is added, keeping Gradle authoritative for Java tooling.

### Rationale

- **Unified Oxc Toolchain & Clean Separation of Concerns:** The repository already runs on Vite 8 (Rolldown/Oxc) and Oxlint ([ADR 0003](0003-oxlint-static-analysis.md)). Adopting Oxfmt keeps linting and formatting strictly decoupled as separate tools while sharing one parser family, configuration model, and IDE integration (`oxfmt --lsp`) without conflicting formatting rules.
- **Reduced Supply-Chain Attack Surface (No Third-Party Plugin Execution):** Prettier deployments commonly accumulate third-party plugins (for TOML, import/class sorting, or Java), each executing arbitrary JavaScript on developer machines and CI runners. Oxfmt intentionally does not load third-party Prettier plugins and provides broad built-in format coverage (including TOML and sorting utilities), minimizing `devDependencies` risk in line with [ADR 0002](0002-pnpm-package-manager.md).
- **Prettier Compatibility & Low Exit Cost:** Oxfmt follows Prettier's formatting standard and configuration options (`semi`, `singleQuote`, `tabWidth`, `printWidth`, etc.), ensuring familiar output for contributors and keeping migration back to Prettier trivial if ever needed.
- **Fast CI Verification:** Rust-backed execution makes running `oxfmt --check` across the entire monorepo significantly faster than Node.js-based Prettier, keeping CI gates lightweight and non-intrusive.
- **Clean Polyglot Boundary:** Avoiding `prettier-plugin-java` prevents coupling `apps/api` Java formatting to Node.js/npm dependencies and preserves idiomatic JVM tooling via Gradle.

## Security Considerations (SSE Focus)

- **Security Objectives (CIA):**
  - **Integrity:** Deterministic formatting enforced via `oxfmt --check` in CI eliminates style-related diff noise, improving **security code review accuracy** and making covert logic changes or visually deceptive modifications harder to conceal in pull requests. Disallowing arbitrary third-party formatter plugins prevents plugin-based code execution during local saves or CI checks.
  - **Confidentiality:** Eliminating external formatter plugins reduces the risk of compromised `devDependencies` reading local environment variables, tokens, or source files during editor auto-formatting or CI runs.
  - **Availability:** Fast, read-only CI checks (`oxfmt --check`) keep pipelines responsive without slowing down security verification workflows.
- **Risks & Mitigations:**
  - **Prebuilt Native Binary & Bundled Formatter Integrity:** Oxfmt distributes platform-specific native binaries (and internally delegates selected non-Rust formats such as YAML/Markdown/CSS to a bundled Prettier runtime).
    - _Mitigation:_ Pin `oxfmt` in root `package.json`, rely on SHA-512 integrity hashes in `pnpm-lock.yaml`, enforce `pnpm install --frozen-lockfile` in CI, and maintain `supportedArchitectures` (`win32`, `linux`, `darwin` on `x64`/`arm64`) and `pnpm-workspace.yaml` hardening (`minimumReleaseAge: 1440`, `strictDepBuilds: true`) per [ADR 0002](0002-pnpm-package-manager.md).
  - **Unintended Modification of Generated, Lock, or Sensitive Files:** Running a repository-wide formatter without strict ignore rules could rewrite lockfiles (`pnpm-lock.yaml`), generated build outputs (`dist/**`, `apps/api/build/**`), or Gradle wrapper assets.
    - _Mitigation:_ Maintain explicit ignore patterns (e.g., `.oxfmtrc.jsonc` `ignorePatterns` / `.prettierignore`) excluding `pnpm-lock.yaml`, `dist/`, `build/`, `.turbo/`, `.gradle/`, `apps/api/gradle/`, and `**/*.java`, and always run read-only `oxfmt --check` (never write mode) in CI.
  - **Tool Maturity & Default Divergence from Prettier:** Oxfmt is younger than Prettier and uses `printWidth: 100` by default (vs. Prettier's `80`), which could cause unexpected reformatting if left implicit.
    - _Mitigation:_ Explicitly pin formatting options (including `printWidth`, quotes, and semicolons) in `.oxfmtrc.jsonc` so behavior remains deterministic across Oxfmt upgrades.

## Consequences

- **Positive:**
  - Cohesive Oxc-based developer toolchain (Vite 8 + Oxlint + Oxfmt) while maintaining clear separation between linting and formatting.
  - Smaller `devDependencies` supply-chain surface with no third-party Prettier plugins required.
  - High-speed repository-wide formatting and read-only CI enforcement (`oxfmt --check`), producing cleaner diffs for security reviews.
  - Low lock-in due to Prettier-compatible configuration and formatting conventions.
- **Negative:**
  - Newer tool than Prettier; occasional edge-case formatting differences or rapid minor updates require pinned versions and explicit config options.
  - Does not format Java files in `apps/api`; backend formatting requires a separate Gradle-based formatter (e.g., Spotless) if enforced.
  - Follow-up setup required: install pinned `oxfmt` at root, add `.oxfmtrc.jsonc` with ignore rules, wire root `format` / `format:check` scripts, and integrate `format:check` into CI.
