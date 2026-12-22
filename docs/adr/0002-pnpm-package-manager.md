# ADR 0002: Use pnpm as Package Manager for Supply-Chain Security

- **Status:** Accepted
- **Date:** 2026-12-01
- **Context:** Repository Tooling, Supply-Chain Security, Frontend (`apps/web`), Workspace Management, CI/CD (complementary to [ADR 0001](0001-turborepo-monorepo-orchestrator.md))

## Context and Problem Statement

Within this Secure Software Engineering (SSE) polyglot monorepo, the root workspace and frontend (`apps/web`, React/TypeScript/Vite) rely on the npm ecosystem alongside Turborepo orchestration (see [ADR 0001](0001-turborepo-monorepo-orchestrator.md)), while `apps/api` uses Gradle for Spring Boot/Java. JavaScript package managers are a frequent target of software supply-chain attacks (malicious lifecycle scripts, compromised fresh releases, exotic transitive URLs, and phantom dependencies). In addition, development spans heterogeneous environments—including **Windows ARM64** workstations and **Linux** CI runners—requiring deterministic cross-platform resolution.

The core question is: **Which JavaScript package manager provides the strongest built-in supply-chain security controls, auditability, and cross-platform determinism without introducing unnecessary runtime coupling?**

## Considered Options

1. **pnpm** – Strict, content-addressable Node.js package manager with non-flat symlinked `node_modules`, declarative supply-chain hardening in `pnpm-workspace.yaml`, plaintext YAML lockfile (`pnpm-lock.yaml`), built-in `pnpm audit` / `pnpm sbom`, and explicit `supportedArchitectures` support.
2. **Bun** – All-in-one JavaScript/TypeScript toolkit bundling a custom runtime engine (JavaScriptCore-based) with a fast package manager, but offering weaker declarative supply-chain defaults and coupling workflows to a non-Node runtime engine.
3. **npm** – Default Node.js package manager using a flat, hoisted `node_modules` structure that allows phantom dependencies and lacks native declarative guardrails such as release-age cooldowns, exotic subdependency blocking, and strict per-package build-script allowlists.

## Decision

Chosen option: **pnpm** (pinned to `pnpm@12.0.0` via `devEngines.packageManager` in root `package.json`, running on Node.js `>=24.0.0`).

Workspace boundaries and security policies are centrally declared in `pnpm-workspace.yaml`:

- `minimumReleaseAge: 1440` (24-hour cooldown for newly published package versions)
- `blockExoticSubdeps: true` (blocks transitive dependencies fetched from non-registry URLs/tarballs/git refs)
- `strictDepBuilds: true` with an explicit `allowBuilds` allowlist (currently restricted to `esbuild: true`)
- `supportedArchitectures` (`os: [win32, linux, darwin]`, `cpu: [x64, arm64]`)

### Rationale

- **Phantom Dependency Prevention (Strict Symlinks):** Unlike `npm`'s flat hoisting, `pnpm` isolates dependencies inside a content-addressable virtual store and exposes only explicitly declared packages via strict symlinks. `apps/web` and future `packages/*` cannot accidentally import undeclared transitive dependencies.
- **Declarative Supply-Chain Hardening:** Security controls (`minimumReleaseAge`, `blockExoticSubdeps`, `strictDepBuilds`, `allowBuilds`) live directly in version-controlled `pnpm-workspace.yaml`, providing enforceable, reviewable defaults that neither `npm` nor `Bun` match out of the box.
- **Plaintext Auditability & Ecosystem Tooling:** `pnpm-lock.yaml` (`lockfileVersion: '9.0'`) is human-readable YAML containing SHA-512 integrity digests, making transitive dependency changes transparent in Git diffs and code reviews. Native `pnpm audit` and `pnpm sbom` support continuous vulnerability management and SBOM generation.
- **Standard Node.js Runtime & Cross-Platform Determinism:** Choosing `pnpm` avoids adopting Bun's separate runtime engine and its potential compatibility/maturity risks with Node-centric tooling (Vite, Turborepo, `oxlint`). Configuring `supportedArchitectures` guarantees that a single lockfile resolves native optional binaries reliably across Windows ARM64 developer machines, macOS, and Linux CI.

## Security Considerations

- **Security Objectives (CIA):**
  - **Confidentiality:** `strictDepBuilds: true` blocks arbitrary third-party `preinstall`/`postinstall` scripts by default, substantially lowering the risk of malicious install hooks exfiltrating developer credentials, tokens, or environment secrets.
  - **Integrity:** SHA-512 integrity hashes in `pnpm-lock.yaml`, `--frozen-lockfile` CI enforcement, strict symlink isolation, `blockExoticSubdeps: true`, and `minimumReleaseAge: 1440` protect the dependency graph against tampering, phantom dependencies, exotic source injection, and freshly published malicious releases.
  - **Availability:** Explicit `supportedArchitectures` prevents platform-specific lockfile breakage between Windows ARM64 and Linux CI, while `pnpm audit` and `pnpm sbom` enable timely detection and remediation of vulnerable dependencies.
- **Risks & Mitigations:**
  - **Residual Code Execution via `allowBuilds`:** Packages explicitly listed in `allowBuilds` (currently `esbuild`) can still run build/install scripts on developer and CI hosts.
    - _Mitigation:_ Enforce a **mandatory security review** (pull request approval with explicit technical justification) before adding or modifying any entry in `allowBuilds`, and periodically review existing entries to keep the allowlist minimal.
  - **Lockfile Drift & Unpinned Tooling:** Running non-frozen installs in CI or using mismatched package manager versions can silently alter resolved dependencies or bypass workspace security policies.
    - _Mitigation:_ Require `pnpm install --frozen-lockfile` in all CI pipelines, enforce exact package manager pinning via `devEngines.packageManager` (`pnpm@12.0.0`) and lockfile `packageManagerDependencies`, and review `pnpm-lock.yaml` diffs in pull requests.
  - **Cooldown Delay for Emergency Security Fixes:** `minimumReleaseAge: 1440` blocks packages published within the last 24 hours, which could delay immediate adoption of an urgent zero-day CVE patch.
    - _Mitigation:_ Maintain a documented, peer-reviewed exception process for emergency security patches when waiting 24 hours poses a higher risk than adopting a newly released fix.
  - **Polyglot Coverage Boundary:** `pnpm` hardening, `pnpm audit`, and `pnpm sbom` govern only Node.js/TypeScript dependencies (`apps/web` and root tooling), not Java/Gradle dependencies in `apps/api`.
    - _Mitigation:_ Complement `pnpm` controls with corresponding Gradle dependency verification, vulnerability scanning, and SBOM generation for `apps/api`.

## Consequences

- **Positive:**
  - Strong, version-controlled supply-chain defense-in-depth directly enforced at install time.
  - Strict isolation eliminates phantom dependencies and makes dependency graphs explicit and auditable.
  - Clean, reviewable plaintext lockfile (`pnpm-lock.yaml`) with SHA-512 integrity verification and native `pnpm audit` / `pnpm sbom` support.
  - Reliable cross-platform lockfile resolution across Windows ARM64, macOS, and Linux CI without introducing a non-Node runtime engine.
- **Negative:**
  - Newly added packages that rely on native postinstall/build scripts fail by default until explicitly reviewed and added to `allowBuilds`.
  - The 24-hour `minimumReleaseAge` cooldown adds friction when adopting freshly published package versions or urgent patches.
  - Tools or packages that implicitly rely on hoisted (phantom) dependencies may require explicit dependency declarations or configuration adjustments.
  - Java/Gradle dependencies in `apps/api` remain outside `pnpm`'s governance and require separate SSE tooling.
