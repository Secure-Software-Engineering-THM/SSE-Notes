# ADR 0010: Use SonarQube Cloud for Continuous Code Quality, SAST, and Coverage Analysis

- **Status:** Proposed
- **Date:** 2026-12-22
- **Context:** CI/CD (`.github/workflows/ci.yml`, `.github/workflows/_sonarqube.yml`), Root Configuration (`sonar-project.properties`), Frontend (`apps/web`), Backend (`apps/api`), complementary to [ADR 0003](0003-oxlint-static-analysis.md), [ADR 0005](0005-checkstyle-and-spotless-for-java-backend-quality-checks.md), [ADR 0007](0007-trivy-security-and-vulnerability-scanning.md), [ADR 0008](0008-vitest-and-react-testing-library-for-frontend-testing.md), and [ADR 0009](0009-jacoco-for-backend-test-coverage.md)

## Context and Problem Statement

The repository enforces local static linting and formatting (Oxlint, Oxfmt, Checkstyle, Spotless), dependency/container vulnerability scanning (Trivy, `pnpm audit`, GitHub Dependency Review), and test coverage gates (Vitest V8 and JaCoCo). However, two gaps remain across the polyglot monorepo:

1. **Unified cross-stack SAST and maintainability analysis:** Local linters enforce syntax and style rules but do not perform deep data-flow SAST (e.g., SQL injection, taint analysis, security hotspots, cognitive complexity, duplication tracking) across both Java (`apps/api`) and TypeScript/React (`apps/web`).
2. **Centralized coverage reporting and PR feedback:** Downloading raw HTML/XML/LCOV CI artifacts does not provide historical coverage trends, new-code diff coverage, or unified pull-request quality decoration without maintaining custom GitHub Actions reporting scripts.

The core question is: **Which automated code-quality, SAST, and coverage-reporting platform should be integrated into the CI/CD pipeline for both `apps/api` and `apps/web`?**

## Considered Options

1. **SonarQube Cloud (`SonarSource/sonarqube-scan-action`, SHA-pinned `v8.5.1`) with `sonar-project.properties` consuming CI coverage artifacts** – Managed SaaS platform (free for public GitHub repositories) offering multi-language SAST, Security Hotspots, Quality Gates, native JaCoCo XML and LCOV ingestion, and automated GitHub PR decoration via an official action.
2. **Self-hosted SonarQube Server** – Keeps all source analysis and telemetry on self-managed infrastructure, but requires operating, securing, patching, and exposing a dedicated server and database for a university project, introducing significant operational and availability overhead.
3. **Codecov (`codecov/codecov-action`) or custom GitHub Actions PR-comment scripts** – Handles coverage visualization and PR comments, but provides no SAST, taint analysis, Security Hotspots, or code-maintainability Quality Gate, and custom scripts add ongoing maintenance burden inside `.github/actions/`.

## Decision

Chosen option: **Option 1 — SonarQube Cloud (`sonarcloud.io`) invoked via `SonarSource/sonarqube-scan-action` (`v8.5.1`, SHA-pinned `70bad232163b09d998ea0707ee80c0ec80798c16`) using repository-root `sonar-project.properties` and CI coverage artifacts.**

The integration is structured into three parts:

- **Repository configuration (`sonar-project.properties`):**
  - Uses SonarQube Cloud's whole-project analysis scope UX (omitting deprecated/no-op `sonar.sources`, `sonar.tests`, and `sonar.test.inclusions`), disables the SCM sensor (`sonar.scm.disabled=true`, `sonar.scm.exclusions.disabled=true`) because this repository uses Git SHA-256 object format (`extensions.objectformat=sha256`), which Eclipse JGit in `sonar-scm-git` does not yet support (`eclipse-jgit/jgit#73`), and applies explicit `sonar.exclusions` for generated/build/report/cache/dependency/SBOM artifacts (`**/build/**`, `**/dist/**`, `**/coverage/**`, `**/node_modules/**`, `**/.gradle/**`, `**/.turbo/**`, `**/.scannerwork/**`, `**/*.cdx.json`, `**/*.spdx.json`).
  - Aligns `sonar.coverage.exclusions` (`apps/api/src/main/java/de/thm/sse_notes/api/ApiApplication.java`, `apps/web/src/main.tsx`, `apps/web/src/**/*.d.ts`, `apps/web/src/test/**`, `apps/web/src/**/*.test.{ts,tsx}`, `apps/web/src/**/*.spec.{ts,tsx}`, `apps/web/vite.config.ts`) with the JaCoCo and Vitest exclusions ([ADR 0008](0008-vitest-and-react-testing-library-for-frontend-testing.md), [ADR 0009](0009-jacoco-for-backend-test-coverage.md)).
  - Configures Java 21 analysis (`sonar.java.source=21`, `sonar.java.binaries=apps/api/build/classes/java/main`, `sonar.java.test.binaries=apps/api/build/classes/java/test`), backend test and coverage reports (`sonar.coverage.jacoco.xmlReportPaths=apps/api/build/reports/jacoco/test/jacocoTestReport.xml`, `sonar.junit.reportPaths=apps/api/build/test-results/test`), and TypeScript/frontend analysis (`sonar.typescript.tsconfigPaths=apps/web/tsconfig.app.json,apps/web/tsconfig.node.json`, `sonar.javascript.lcov.reportPaths=apps/web/coverage/lcov.info`).
- **Reusable workflow (`.github/workflows/_sonarqube.yml`):**
  - Uses `permissions: {}` at workflow root and `contents: read` at job level (`ubuntu-26.04`, `timeout-minutes: 15`).
  - Checks out full git history (`actions/checkout` `v7.0.1`, SHA-pinned `3d3c42e5aac5ba805825da76410c181273ba90b1`, `fetch-depth: 0`, `persist-credentials: false`) for accurate blame and New Code analysis.
  - Restores warm caches via `./.github/actions/setup-backend` (Java 21 + Gradle cache for SonarScanner CLI build-system detection and Java classpath libraries) and `./.github/actions/setup-pnpm` (`require-lockfile: "true"`, providing `node_modules` for type-aware TypeScript analysis).
  - Downloads `backend-classes`, `backend-coverage`, `backend-test-results`, and `frontend-coverage` artifacts via `actions/download-artifact` (`v8.0.1`, SHA-pinned `3e5f45b2cfb9172054b4087a40e8e0b5a5461e7c`), normalizes Vitest's workspace-relative LCOV paths (`SF:src/...` to `SF:apps/web/src/...`), caches `~/.sonar/cache` via `actions/cache` (`v6.1.0`, SHA-pinned `55cc8345863c7cc4c66a329aec7e433d2d1c52a9`), and runs `SonarSource/sonarqube-scan-action` with `SONAR_TOKEN`, `-Dsonar.organization=secure-software-engineering-thm`, `-Dsonar.projectKey=Secure-Software-Engineering-THM_SSE-Notes`, `-Dsonar.qualitygate.wait=true`, and `-Dsonar.qualitygate.timeout=300`.
- **Orchestrator wiring (`.github/workflows/ci.yml`):**
  - Runs `sonarqube` after `needs: [checks-frontend, checks-backend]` with `contents: read` and explicit `secrets: SONAR_TOKEN`.
  - Guards execution with `if: github.event_name != 'pull_request' || github.event.pull_request.head.repo.full_name == github.repository` to prevent failures or secret exposure on external fork PRs.
  - Replaces the need for custom PR-comment scripts; `_checks-backend.yml` and `_checks-frontend.yml` retain least-privilege `contents: read` and direct `actions/upload-artifact` uploads only.

### Rationale

- **Defense-in-depth SAST + unified coverage:** Complements dependency/container scanning ([ADR 0007](0007-trivy-security-and-vulnerability-scanning.md)) and fast local linters ([ADR 0003](0003-oxlint-static-analysis.md), [ADR 0005](0005-checkstyle-and-spotless-for-java-backend-quality-checks.md)) with cross-file static security analysis, Security Hotspots, and combined Java + TypeScript coverage tracking in one dashboard.
- **No custom CI reporting scripts:** Delegating PR decoration, coverage deltas, and Quality Gates to SonarQube Cloud removes custom Python/shell PR-comment logic and drops `pull-requests: write` permissions from both check jobs.
- **Clean CI job separation:** Reusing `backend-classes`, `backend-coverage`, `backend-test-results`, and `frontend-coverage` artifacts together with warm Gradle and pnpm caches enables full semantic Java and TypeScript SAST without re-running builds, tests, or MariaDB service containers inside the SonarQube job.

## Security Considerations

- **Security Objectives (CIA):**
  - **Confidentiality:** Source code is transmitted to SonarQube Cloud (`sonarcloud.io`), which is acceptable because this repository is public; `SONAR_TOKEN` is stored exclusively as an encrypted GitHub Actions secret and never exposed to fork pull requests.
  - **Integrity:** SAST rules, Security Hotspots, and Quality Gates help catch injection flaws, weak cryptography, and unsafe patterns before merge. Every GitHub Action in `_sonarqube.yml` is pinned to a full 40-character commit SHA and maintained via Dependabot.
  - **Availability:** SonarQube Cloud is an external SaaS dependency; transient outages could delay the `sonarqube` CI job, though core frontend/backend build, lint, test, and coverage gates run independently beforehand.
- **Risks & Mitigations:**
  - **`SONAR_TOKEN` credential exposure or misuse:** Mitigated by passing `SONAR_TOKEN` explicitly only to `_sonarqube.yml`, guarding `ci.yml` against fork PRs (`head.repo.full_name == github.repository`), setting `persist-credentials: false` on checkout, and scoping the token in SonarQube Cloud to analysis permissions only.
  - **Over-privileged CI workflows:** Mitigated by keeping `permissions: {}` at root and `contents: read` on `checks-frontend`, `checks-backend`, and `sonarqube` (PR decoration is handled by the SonarQube Cloud GitHub App rather than granting `pull-requests: write` to workflow steps).
  - **Third-party scanner container/action supply chain:** Mitigated by using the official vendor action `SonarSource/sonarqube-scan-action` pinned to immutable commit SHA `70bad232163b09d998ea0707ee80c0ec80798c16` (`v8.5.1`) and reviewing Dependabot updates.
  - **Silent 0% coverage from path mismatches:** Mitigated by normalizing `apps/web/coverage/lcov.info` `SF:` prefixes to `apps/web/` and passing compiled `apps/api` classes (`backend-classes` artifact for `sonar.java.binaries` and `sonar.java.test.binaries`) before scanning.

## Consequences

- **Positive:**
  - Unified Quality Gate, SAST, Security Hotspots, and combined backend/frontend coverage reporting on `main` and every same-repository pull request.
  - Simpler, more secure CI workflows with least-privilege `contents: read` permissions and no custom PR-comment scripts to maintain.
  - Historical trend tracking for coverage, duplications, and code smells across the monorepo.
- **Negative:**
  - Introduces an external SaaS dependency (`sonarcloud.io`) and requires configuring and rotating the `SONAR_TOKEN` secret.
  - External fork pull requests skip the `sonarqube` job (though they still run all frontend/backend tests, 80% coverage gates, and artifact uploads).
  - Uploads short-lived `backend-classes` and `backend-test-results` artifacts (`retention-days: 1`) from `_checks-backend.yml` to pass compiled Java bytecode and JUnit execution reports to `_sonarqube.yml`.
  - Restores Gradle and pnpm caches (`setup-backend`, `setup-pnpm`) in `_sonarqube.yml` to support build-system detection and type-aware TypeScript analysis, and waits up to 300 s for Quality Gate evaluation (`-Dsonar.qualitygate.wait=true`).
  - Disabling SCM (`sonar.scm.disabled=true`, `sonar.scm.exclusions.disabled=true`) due to Git SHA-256 / JGit incompatibility (`eclipse-jgit/jgit#73`) disables line-level `git blame` and automatic issue assignment in SonarQube Cloud until upstream JGit supports SHA-256 repositories.
