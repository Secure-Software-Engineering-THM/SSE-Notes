# ADR 0008: Use Vitest, V8 Coverage, jsdom, and React Testing Library for Frontend Testing

- **Status:** Proposed
- **Date:** 2026-12-22
- **Context:** Frontend (`apps/web` – React 19, TypeScript 7, Vite 8), Monorepo Build (`turbo.json`), CI/CD (`.github/workflows/_checks-frontend.yml`), complementary to [ADR 0001](0001-turborepo-monorepo-orchestrator.md), [ADR 0002](0002-pnpm-package-manager.md), and [ADR 0003](0003-oxlint-static-analysis.md)

## Context and Problem Statement

The frontend in `apps/web` is built with React `19.3.1`, TypeScript `~7.0.2`, and Vite `8.4.0` (Rolldown/Oxc pipeline), orchestrated through Turborepo (`turbo.json`) and pnpm (`pnpm-workspace.yaml` with `minimumReleaseAge: 1440`, `blockExoticSubdeps: true`, and `strictDepBuilds: true`). Until now, `apps/web/package.json` defined no test runner or coverage tooling, causing `turbo run test` in `.github/workflows/_checks-frontend.yml` to skip frontend testing silently.

The frontend requires an automated unit and component test stack that:

- Integrates natively with the existing Vite 8 and TypeScript 7 configuration without duplicating bundler or transform pipelines.
- Produces both human-readable reports and machine-readable LCOV (`apps/web/coverage/lcov.info`) and JSON summary reports for CI artifacts and downstream SonarQube analysis.
- Enforces a minimum coverage gate (`80%`) locally and in CI while remaining compatible with Turborepo task caching and strict pnpm supply-chain policies.

The core question is: **Which test runner, DOM environment, component-testing library, and coverage provider should be adopted for `apps/web`?**

## Considered Options

1. **Vitest (`^5.1.2`) + `@vitest/coverage-v8` (`^5.1.2`) + `jsdom` (`^31.3.0`) + `@testing-library/react` (`^16.3.3`) + `@testing-library/jest-dom` (`^8.0.0`)** – Vite-native test runner reusing `apps/web/vite.config.ts`, native V8 bytecode coverage, standard `jsdom` browser environment, and behavior-focused React Testing Library assertions.
2. **Jest + `ts-jest` / `@swc/jest` + Istanbul coverage + React Testing Library** – Mature test ecosystem, but requires a separate module-resolution and TypeScript/ESM transform pipeline parallel to Vite 8, increasing configuration drift and maintenance overhead.
3. **Vitest + `happy-dom` + `@vitest/coverage-istanbul`** – Faster lightweight DOM emulation with AST-based Istanbul instrumentation, but `happy-dom` has a smaller spec-compliance footprint and a history of VM-escape/RCE security advisories when evaluating untrusted DOM content, while Istanbul adds extra AST transformation overhead compared to Node.js V8 coverage.

## Decision

Chosen option: **Option 1 — Vitest (`^5.1.2`) with `@vitest/coverage-v8` (`^5.1.2`), `jsdom` (`^31.3.0`), `@testing-library/react` (`^16.3.3`), and `@testing-library/jest-dom` (`^8.0.0`).**

The configuration is implemented across the frontend workspace and monorepo pipeline:

- **`apps/web/vite.config.ts`:** Enables `/// <reference types="vitest/config" />` while keeping `defineConfig` from `"vite"` (preserving `@vitejs/devtools-vite` type augmentations). Configures `test.environment: "jsdom"`, `test.setupFiles: ["./src/test/setup.ts"]`, and `test.coverage`:
  - `provider: "v8"`
  - `reporter: ["text", "html", "lcov", "json-summary"]`
  - `reportsDirectory: "./coverage"`
  - `include: ["src/**/*.{ts,tsx}"]`
  - `exclude`: `src/main.tsx` (React bootstrap entry point), `src/**/*.test.{ts,tsx}`, `src/**/*.spec.{ts,tsx}`, `src/test/**`, and `src/**/*.d.ts`
  - `thresholds`: `80%` minimum for `lines`, `branches`, `functions`, and `statements`
- **`apps/web/src/test/setup.ts`:** Imports `@testing-library/jest-dom/vitest` and runs React Testing Library `cleanup()` in `afterEach`.
- **`apps/web/package.json`:** Adds `"test": "vitest run --coverage"` (non-interactive CI and root `pnpm test` execution) and `"test:watch": "vitest"` (local development).
- **Monorepo caching & hygiene:**
  - `turbo.json` configures `tasks.test.outputs` with `coverage/**` so Turborepo restores generated coverage reports on cache hits in CI.
  - `.oxfmtrc.jsonc`, `.dockerignore`, and `apps/web/.gitignore` exclude `coverage/**` so generated reports are never formatted, shipped in Docker contexts, or committed.
- **CI artifact upload (`.github/workflows/_checks-frontend.yml`):** Uploads `apps/web/coverage` as the `frontend-coverage` artifact (`retention-days: 7`) via `actions/upload-artifact` (`v7.0.2`, SHA-pinned `cf430e030ddbb5b0abf93d22962f4752f3646cd9`) guarded with `if: ${{ !cancelled() && hashFiles('apps/web/coverage/lcov.info') != '' }}` so reports remain inspectable even when the 80% gate fails.

### Rationale

- **Single build and transform pipeline:** Vitest 5 natively supports Vite 8 (Rolldown/Oxc) and shares `apps/web/vite.config.ts`, handling React JSX, TypeScript 7, CSS, and static asset imports identically between production builds and tests.
- **Native V8 coverage with zero AST rewriting:** `@vitest/coverage-v8` collects coverage directly from the Node.js 24 V8 engine, emits `lcov.info` for SonarQube and HTML/text reports for developers, and enforces the 80% thresholds cleanly.
- **Explicit, strict TypeScript hygiene:** Test files explicitly import `{ describe, expect, it }` from `"vitest"` (avoiding implicit global pollution) and pass `tsc -b` (`verbatimModuleSyntax`, `erasableSyntaxOnly`, `noUnusedLocals`) and `oxlint --deny-warnings` (`typescript/no-explicit-any: "error"`).
- **User-centric component testing:** React Testing Library tests accessible roles and rendered behavior rather than internal component implementation details, encouraging accessible markup.
- **Supply-chain compatibility:** All installed packages passed `pnpm-workspace.yaml` policies (`minimumReleaseAge: 1440`, `strictDepBuilds: true`, `blockExoticSubdeps: true`, no new `allowBuilds` entries required) and `pnpm audit --audit-level=moderate` with zero reported vulnerabilities.

## Security Considerations

- **Security Objectives (CIA):**
  - **Integrity:** Automated tests and an 80% coverage gate (`lines`, `branches`, `functions`, `statements`) detect functional and security-control regressions (e.g., input handling, auth UI state, safe rendering) before merge.
  - **Confidentiality & Availability:** Test tooling runs strictly at development and CI time (`devDependencies`) and is excluded from the production Nginx image (`apps/web/Dockerfile` copies only `apps/web/dist`).
- **Risks & Mitigations:**
  - **Expanded `devDependencies` supply-chain surface (`+82` packages, notably `jsdom` transitive dependencies):** Mitigated by pnpm lockfile pinning, `minimumReleaseAge: 1440`, `strictDepBuilds: true`, `blockExoticSubdeps: true` ([ADR 0002](0002-pnpm-package-manager.md)), automated `pnpm audit --audit-level=moderate`, GitHub Dependency Review, Trivy lockfile scans ([ADR 0007](0007-trivy-security-and-vulnerability-scanning.md)), and weekly Dependabot updates.
  - **DOM emulator script-execution risks:** Choosing `jsdom` over `happy-dom` avoids `happy-dom`'s recurring VM-sandbox escape advisories, and tests run only on trusted repository code without executing remote scripts.
  - **Coverage gate bypass via cache or exclusions:** Exclusions are narrowly limited to `src/main.tsx`, test helpers/specs, and `.d.ts` files. Including `coverage/**` in `turbo.json` prevents stale or missing coverage artifacts on Turborepo cache hits.

## Consequences

- **Positive:**
  - Frontend tests and 80% coverage enforcement run automatically via `pnpm test` and in CI (`_checks-frontend.yml`).
  - Zero duplicate bundler configuration; Vite 8 and Vitest 5 share plugins and transforms.
  - Standardized `lcov.info` and HTML coverage artifacts are available for developers and SonarQube analysis.
- **Negative:**
  - Adds 82 transitive `devDependencies` to `pnpm-lock.yaml`, increasing Dependabot and vulnerability-triage maintenance surface.
  - `jsdom` does not emulate real browser layout, CSP enforcement, or full Web Crypto / fetch edge cases; end-to-end browser verification remains a separate concern.
  - Every new frontend feature must maintain at least 80% line, branch, function, and statement coverage to pass CI.
