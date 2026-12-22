# ADR 0009: Use JaCoCo for Backend Test Coverage and Threshold Enforcement

- **Status:** Proposed
- **Date:** 2026-12-22
- **Context:** Backend (`apps/api` – Spring Boot 4.2.1, Java 21, Gradle 9.9.3), Monorepo Build (`turbo.json`), CI/CD (`.github/workflows/_checks-backend.yml`), complementary to [ADR 0005](0005-checkstyle-and-spotless-for-java-backend-quality-checks.md)

## Context and Problem Statement

The Spring Boot backend in `apps/api` runs JUnit 5 tests via Gradle (`useJUnitPlatform()`) alongside Spotless and Checkstyle ([ADR 0005](0005-checkstyle-and-spotless-for-java-backend-quality-checks.md)). Previously, running `./gradlew check` executed tests without measuring code coverage, generating coverage reports, or enforcing a minimum test coverage baseline.

In a security-critical backend (authentication, authorization, Argon2 password hashing, security filter chains), untested branches or configurations can silently introduce authorization bypasses or regressions. The backend needs Gradle-native coverage measurement that:

- Supports Java 21 bytecode on Gradle `9.9.3` with an explicitly pinned tool version.
- Generates XML reports for downstream SonarQube ingestion and HTML reports for developer inspection.
- Enforces an `80%` minimum coverage gate during `check` while still producing coverage reports when the gate fails.

The core question is: **Which coverage tool and enforcement configuration should be integrated into the Gradle backend build?**

## Considered Options

1. **Gradle core `jacoco` plugin (`toolVersion = "0.8.16"`) with XML/HTML reports and an 80% `LINE` verification gate** – Standard, Gradle-native Java bytecode coverage engine with official Java 21+ support, built-in `jacocoTestReport` and `jacocoTestCoverageVerification` tasks, and first-class SonarQube XML import.
2. **JetBrains Kover (`org.jetbrains.kotlinx.kover`)** – Modern Gradle coverage plugin using the IntelliJ coverage agent, primarily optimized for Kotlin multiplatform projects; adds an external third-party Gradle plugin where standard Java/Spring projects already have built-in JaCoCo support.
3. **JUnit 5 tests without coverage instrumentation or Gradle threshold gating** – Keeps build times slightly lower, but provides no objective visibility into untested security-relevant code paths and no automated regression gate.

## Decision

Chosen option: **Option 1 — Gradle core `jacoco` plugin pinned to `toolVersion = "0.8.16"` with XML/HTML reporting and an 80% `LINE` coverage verification gate.**

The configuration is maintained in `apps/api/build.gradle.kts`, `apps/api/package.json`, `turbo.json`, and `.github/workflows/_checks-backend.yml`:

- **Plugin & pinned version:** Applies Gradle's built-in `jacoco` plugin and explicitly pins `jacoco { toolVersion = "0.8.16" }` (consistent with pinned Checkstyle `14.5.0`, Spotless `8.12.0`, and Google Java Format `2.0.0` in [ADR 0005](0005-checkstyle-and-spotless-for-java-backend-quality-checks.md)).
- **Exclusions:** Excludes only `de/thm/sse_notes/api/ApiApplication.class` (the Spring Boot `main()` bootstrap class) from both `jacocoTestReport` and `jacocoTestCoverageVerification`.
- **Task wiring & fail-safe report generation:**
  - `tasks.withType<Test>` runs `finalizedBy(tasks.jacocoTestReport)`.
  - `tasks.jacocoTestReport` depends on `tasks.test` and writes `apps/api/build/reports/jacoco/test/jacocoTestReport.xml` (`xml = true`) and `apps/api/build/reports/jacoco/test/html/` (`html = true`, `csv = false`).
  - `tasks.jacocoTestCoverageVerification` depends on `tasks.jacocoTestReport` and enforces `counter = "LINE"`, `value = "COVEREDRATIO"`, `minimum = "0.80"`. Ordering verification after report generation guarantees that XML and HTML reports exist on disk even when the gate fails.
  - `tasks.check` depends on `tasks.jacocoTestCoverageVerification`, so CI (`gradle check bootJar`) enforces the coverage gate automatically.
- **Workspace & CI integration:**
  - `apps/api/package.json` updates `"test"` to `java -jar gradle/wrapper/gradle-wrapper.jar test jacocoTestReport jacocoTestCoverageVerification`.
  - `turbo.json` includes `build/reports/jacoco/**` in `tasks.test.outputs`.
  - `.github/workflows/_checks-backend.yml` uploads `apps/api/build/reports/jacoco/test` as the `backend-coverage` artifact (`retention-days: 7`) via `actions/upload-artifact` (`v7.0.2`, SHA-pinned `cf430e030ddbb5b0abf93d22962f4752f3646cd9`) with `if: ${{ !cancelled() && hashFiles('apps/api/build/reports/jacoco/test/jacocoTestReport.xml') != '' }}`.
- **Security baseline test coverage:** Adds `SecurityConfigurationTest` (`@WebMvcTest` + `@Import(SecurityConfiguration.class)`) verifying default deny-all HTTP responses (`403 Forbidden`), Argon2id password encoding/matching, and fail-closed `UserDetailsService` behavior without requiring a live MariaDB instance.

### Rationale

- **Gradle-native with zero third-party plugin risk:** `jacoco` ships as a core Gradle plugin; only the pinned JaCoCo agent artifact (`0.8.16`) is fetched from Maven Central, keeping the build plugin attack surface minimal.
- **Ecosystem interoperability:** JaCoCo XML is the native Java coverage format expected by SonarQube (`sonar.coverage.jacoco.xmlReportPaths`) and Java IDEs.
- **Deterministic Java 21 compatibility:** Pinning `0.8.16` avoids reliance on Gradle's implicit default version and guarantees full support for Java 21 bytecode features (records, pattern matching, sealed types).
- **Clear failure diagnostics:** Running `jacocoTestReport` before `jacocoTestCoverageVerification` and uploading artifacts with `!cancelled()` ensures developers can inspect exact uncovered lines whenever a PR violates the 80% threshold.

## Security Considerations

- **Security Objectives (CIA):**
  - **Integrity:** Enforcing an 80% line-coverage gate ensures security configurations (`SecurityConfiguration`), validation rules, and business logic cannot be merged completely untested.
  - **Confidentiality & Availability:** JaCoCo instruments test-time JVMs only (`test` task); the production `bootJar` and runtime Docker image (`apps/api/Dockerfile`) contain no JaCoCo agent or coverage data.
- **Risks & Mitigations:**
  - **Build-time agent execution:** The JaCoCo agent attaches to the test JVM during Gradle execution. Mitigated by pinning `toolVersion = "0.8.16"` explicitly in `build.gradle.kts` and reviewing version bumps via Dependabot (`gradle` ecosystem).
  - **Coverage metric gaming / false sense of security:** High line coverage alone does not prove security correctness or branch completeness (especially while `BRANCH` coverage is currently informational until conditional logic grows). Mitigated by pairing JaCoCo with Checkstyle, Trivy scans ([ADR 0007](0007-trivy-security-and-vulnerability-scanning.md)), SonarQube SAST/Quality Gates, and security-focused tests (`SecurityConfigurationTest`).
  - **Overly broad exclusions hiding vulnerabilities:** `jacocoExclusions` is strictly limited to `ApiApplication.class`; security, controller, service, and repository classes are never excluded.

## Consequences

- **Positive:**
  - Every backend build (`./gradlew check`, `pnpm test`, and CI `_checks-backend.yml`) automatically produces JaCoCo XML/HTML reports and enforces at least 80% line coverage.
  - Backend coverage artifacts are uploaded on every CI run (including gate failures) and consumed directly by SonarQube.
  - Security-relevant configuration (`SecurityConfiguration`) is verified with fast `@WebMvcTest` unit/slice tests even without a running database.
- **Negative:**
  - Adds slight JVM instrumentation overhead to `test` execution.
  - Only `LINE` coverage is currently gated at 80%; adding a `BRANCH` minimum threshold should be revisited once conditional domain logic is introduced.
  - Developers must update or add unit/integration tests alongside new production classes to avoid failing `jacocoTestCoverageVerification`.
