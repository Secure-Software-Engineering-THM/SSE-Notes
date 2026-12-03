# ADR 0003: Use Oxlint for Static Code Analysis in `apps/web`

- **Status:** Accepted
- **Date:** 2026-12-01
- **Context:** Frontend (`apps/web` – React 19, TypeScript, Vite 8), Static Code Analysis, Supply-Chain Security, CI/CD (complementary to [ADR 0001](0001-turborepo-monorepo-orchestrator.md) and [ADR 0002](0002-pnpm-package-manager.md))

## Context and Problem Statement

The frontend application (`apps/web`) is built with React 19, TypeScript, and Vite 8 and requires automated static code analysis via `pnpm lint` locally and in CI. Traditional ESLint setups for React and TypeScript pull in a large tree of third-party plugins, parsers, and shareable configs in `devDependencies`, expanding the npm supply-chain attack surface and slowing down CI execution. At the same time, code linting and code formatting should remain deliberately decoupled responsibilities.

The core question is: **Which static code analyzer should be used in `apps/web` to enforce code quality and security rules with minimal `devDependencies` attack surface and fast CI execution?**

## Considered Options

1. **Oxlint** – Standalone, Rust-based linter shipping over 885 built-in rules (covering React, TypeScript, and Oxc) in a single binary without external ESLint plugin packages.
2. **ESLint with plugins** – Established JavaScript/TypeScript linter relying on a modular ecosystem of separate npm packages (e.g., `eslint`, `typescript-eslint`, `eslint-plugin-react`, `eslint-plugin-react-hooks`, `eslint-plugin-react-refresh`) and their transitive dependencies.
3. **Biome** – Combined Rust-based linter and formatter; excluded early to preserve a deliberate separation of concerns between linting and formatting (leaving Oxlint vs. ESLint as the direct comparison).

## Decision

Chosen option: **Oxlint** (`oxlint` in `apps/web/package.json`, configured via `apps/web/.oxlintrc.json` and executed through `pnpm lint` / Turborepo).

Linting is strictly separated from formatting. If automated formatting is needed later, a dedicated formatter (such as **Oxfmt** or **Prettier**) will be added independently.

### Rationale

- **Drastically Reduced Supply-Chain Attack Surface (vs. ESLint):** ESLint requires installing and maintaining dozens of direct and transitive plugin, parser, and config packages in `devDependencies`. Oxlint ships **885+ built-in rules** inside a single native binary with minimal dependency footprint, directly aligning with the SSE supply-chain hardening strategy in [ADR 0002](0002-pnpm-package-manager.md).
- **Built-In Security & React/TypeScript Rules (vs. ESLint):** Core rule families (`react`, `typescript`, `oxc`) are built in without third-party plugins, enabling immediate enforcement of React correctness and security-critical rules such as `react/no-danger: "error"` to prevent unsafe HTML injection (`dangerouslySetInnerHTML`).
- **Fast CI & Local Execution (vs. ESLint):** Written in Rust on the Oxc parser (matching Vite 8's Oxc/Rolldown foundation), Oxlint executes significantly faster than Node.js-based ESLint, keeping `pnpm lint` near-instantaneous in local development and CI pipelines.
- **Deliberate Separation of Linting and Formatting:** Keeping static analysis independent of formatting avoids monolithic tool coupling and lets `apps/web` adopt or swap a standalone formatter (e.g., Oxfmt or Prettier) on demand without affecting lint rules.

## Security Considerations

- **Security Objectives (CIA):**
  - **Confidentiality & Integrity:** Static enforcement of security rules—most notably `react/no-danger: "error"` (mitigating DOM-based XSS via `dangerouslySetInnerHTML`) and `no-eval`—helps prevent client-side script injection, unauthorized DOM manipulation, and sensitive data exposure. Removing dozens of third-party ESLint plugin packages significantly shrinks the npm supply-chain attack surface in `devDependencies`.
  - **Availability:** Fast, deterministic lint execution keeps CI pipelines responsive and reduces developer friction, making security gates less likely to be skipped or disabled.
- **Risks & Mitigations:**
  - **Baseline Security Rules Not Yet Fully Enforced in `.oxlintrc.json`:** `apps/web/.oxlintrc.json` currently enables the `react`, `typescript`, and `oxc` plugins with `react/rules-of-hooks: "error"` and `react/only-export-components: "warn"`, but does not yet explicitly enforce `react/no-danger: "error"` or fail on warnings.
    - _Mitigation:_ Add explicit security baseline rules (`react/no-danger: "error"`, `no-eval: "error"`, `typescript/no-explicit-any: "error"`) to `apps/web/.oxlintrc.json` as mandatory follow-up hardening, and run `oxlint --deny-warnings` in CI.
  - **Prebuilt Native Binary Integrity:** Oxlint distributes platform-specific native binaries via npm optional dependencies.
    - _Mitigation:_ Verify all binary packages via SHA-512 integrity hashes in `pnpm-lock.yaml`, enforce `pnpm install --frozen-lockfile` in CI, and rely on `pnpm-workspace.yaml` controls (`supportedArchitectures`, `minimumReleaseAge: 1440`, `strictDepBuilds: true`) per [ADR 0002](0002-pnpm-package-manager.md).
  - **Rule Suppression Bypass:** Inline suppression comments (e.g., `// oxlint-disable-next-line`) could bypass security-critical rules.
    - _Mitigation:_ Require explicit PR review and written security justification for any inline suppression of security rules such as `react/no-danger`.

## Consequences

- **Positive:**
  - Minimal `devDependencies` graph with 885+ built-in rules in a single binary instead of dozens of ESLint plugin packages.
  - Fast local and CI static analysis with native React 19, TypeScript, and Oxc support.
  - Clean architectural separation between linting (Oxlint) and optional future formatting (e.g., Oxfmt or Prettier).
  - Straightforward declarative configuration in `apps/web/.oxlintrc.json`.
- **Negative:**
  - Specialized niche ESLint community plugins that have no built-in Oxlint equivalent are not automatically available.
  - Formatting is not included out of the box and requires adding a separate formatter tool if automated style formatting is adopted later.
  - Follow-up hardening required in `apps/web/.oxlintrc.json` and CI scripts to explicitly enable `react/no-danger: "error"`, `no-eval: "error"`, `typescript/no-explicit-any: "error"`, and `--deny-warnings`.
