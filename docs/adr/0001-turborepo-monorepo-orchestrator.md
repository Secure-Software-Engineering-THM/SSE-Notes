# ADR 0001: Use Turborepo as Polyglot Monorepo Orchestrator

- **Status:** Accepted
- **Date:** 2026-12-01
- **Context:** Repository Tooling, Frontend (`apps/web`), Backend (`apps/api`), CI/CD

## Context and Problem Statement

The SSE-Notes repository is structured as a polyglot monorepo containing a React/TypeScript frontend (`apps/web`, Vite + `oxlint`) and a Spring Boot/Java backend (`apps/api`, Gradle). Without a unified orchestration layer, developers and CI pipelines must manually invoke heterogeneous toolchains (`pnpm`/Vite vs. Gradle) across directories, leading to inconsistent workflows, redundant rebuilds, and higher maintenance overhead.

The core question is: **How should task execution (`dev`, `build`, `lint`, `test`) and artifact caching be orchestrated across this polyglot monorepo while keeping complexity and attack surface low?**

## Considered Options

1. **Turborepo** – Lightweight, declarative task orchestrator configured via `turbo.json` on top of `pnpm` workspaces, providing unified root scripts, task-graph scheduling, and local content-addressed artifact caching.
2. **Lean setup without a monorepo tool** – Plain `pnpm` workspace scripts, shell scripts, or a Makefile invoking frontend and backend commands directly without a dedicated build orchestrator or cross-task artifact cache.
3. **Nx** – Comprehensive monorepo platform offering deep plugin integrations (including Java/Gradle plugins), workspace generators, background daemons, and advanced project-graph analysis.

## Decision

Chosen option: **Turborepo** (with strictly **local artifact caching** only).

`apps/web` (`@SSE-Notes/web`) and `apps/api` (`@SSE-Notes/api`) are registered as `pnpm` workspace packages. `apps/api` exposes thin `package.json` wrapper scripts (`dev`, `build`, `test`) delegating to the Gradle Wrapper (`java -jar gradle/wrapper/gradle-wrapper.jar ...`), while root `package.json` provides uniform entrypoints (`dev`, `build`, `lint`, `test`) via `turbo --skip-infer run <task>`.

### Rationale

- **Unified Root Scripts & Developer Experience:** A single set of root commands (`pnpm dev`, `pnpm build`, `pnpm lint`, `pnpm test`) orchestrates both `apps/web` and `apps/api` consistently across local development and CI, including interactive TUI output for concurrent `dev` processes.
- **Local Artifact Caching:** Content-addressed local caching in `turbo.json` (`outputs: ["dist/**", "build/libs/**"]`) avoids redundant builds and test executions when inputs are unchanged, complementing Gradle's own build cache without introducing remote cache infrastructure.
- **Minimal Attack Surface & Auditability:** Compared to Nx, Turborepo requires a single, compact `turbo.json` configuration and no complex plugin ecosystem or code generators. Passing `--skip-infer` prevents implicit workspace inference, keeping execution behavior explicit and auditable.
- **Low Lock-In for Polyglot Workflows:** Gradle remains the sole authoritative build system for `apps/api` and Vite/TypeScript for `apps/web`. Because Turborepo only wraps existing scripts, it can be replaced or removed with minimal refactoring.

## Security Considerations

- **Security Objectives (CIA):**
  - **Confidentiality:** Restricting Turborepo strictly to **local caching** prevents source metadata, build logs, or build outputs from ever leaving the developer machine or CI runner to third-party remote cache services. Turborepo's strict environment variable handling further limits accidental leakage of host environment variables into build tasks.
  - **Integrity:** Content-addressed hashing combined with local-only cache isolation eliminates cross-machine and supply-chain **remote cache poisoning** attack vectors. Explicit `outputs` declarations (`dist/**`, `build/libs/**`) constrain which artifacts can be replayed.
  - **Availability:** Parallel task orchestration and local caching improve build and verification speed without creating an external runtime availability dependency on cloud caching services.
- **Risks & Mitigations:**
  - **Supply-Chain Risk (Unpinned Orchestrator Dependency):** Introducing an additional build-time binary increases the Node.js supply-chain footprint; in particular, using a floating version (`"turbo": "latest"` in root `package.json`) risks pulling unvetted releases.
    - _Mitigation:_ Pin `turbo` to an exact version, enforce frozen lockfile installs in CI (`pnpm install --frozen-lockfile`), and maintain the existing `pnpm-workspace.yaml` hardening (`minimumReleaseAge: 1440`, `blockExoticSubdeps: true`, `strictDepBuilds: true`, explicit `allowBuilds` allowlist).
  - **Secret Leakage via Environment Variables or Cached Artifacts:** Build tasks that consume secrets could inadvertently embed sensitive values into cached outputs (`dist/**`, `build/libs/**`).
    - _Mitigation:_ Keep remote caching disabled, avoid injecting runtime secrets during build tasks, explicitly allowlist only non-sensitive build-time variables in `turbo.json` (`env`/`globalEnv`) if needed, and ensure `.env*` files remain excluded from version control and build outputs.
  - **Local Cache Poisoning / Stale Security Builds:** Because Turborepo has no native Java/Gradle AST awareness, unmodeled inputs (e.g., JDK upgrades, external Gradle properties, or tampered local `.turbo` directories) could cause stale artifacts to be restored, potentially masking security patches.
    - _Mitigation:_ Keep `.turbo/` gitignored, invoke Turborepo with `--skip-infer`, explicitly configure task `inputs` if environment/toolchain files affect outputs, and run clean uncached builds (`turbo run build --force`) for security-critical verification and release builds.
  - **Unintended Telemetry / Network Egress:** CLI build tools may transmit telemetry by default.
    - _Mitigation:_ Disable Turborepo telemetry (`TURBO_TELEMETRY_DISABLED=1` / `turbo telemetry disable`) and do not configure remote cache tokens or endpoints.

## Consequences

- **Positive:**
  - Consistent, discoverable root-level commands (`dev`, `build`, `lint`, `test`) for both React/TypeScript and Spring Boot/Java.
  - Faster local and CI feedback loops via parallel task execution and local artifact caching.
  - Significantly lower configuration and maintenance overhead than Nx while avoiding ad-hoc shell/Makefile glue scripts.
  - Zero exposure to remote-cache confidentiality or poisoning risks.
- **Negative:**
  - `apps/api` requires a minimal `package.json` shim to bridge Gradle tasks into the `pnpm`/Turborepo graph.
  - Developers invoking root scripts require Node.js (`>=24.0.0`) and `pnpm` (`12.0.0`) even when working exclusively on the Java backend (direct Gradle invocation in `apps/api` remains possible as a fallback).
  - No native Java/Gradle dependency-graph introspection in Turborepo; accurate input/output modeling and `--force` builds for releases remain a team responsibility.
  - Follow-up hardening required: replace `"turbo": "latest"` in root `package.json` with an exact pinned version.
