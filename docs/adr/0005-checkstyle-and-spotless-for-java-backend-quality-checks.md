# ADR 0005: Use Checkstyle and Spotless for Backend Java Quality Checks

- **Status:** Proposed
- **Date:** 2026-12-13
- **Context:** Backend (`apps/api` – Spring Boot, Java 21), Code Quality, Gradle Build Tooling (complementary to [ADR 0004](0004-oxfmt-code-formatting.md))

## Context and Problem Statement

The backend in `apps/api` needs consistent Java formatting and automated checks for source conventions. The repository already uses Oxfmt for supported repository files, but Java formatting is handled separately within the backend's Gradle build, as described in [ADR 0004](0004-oxfmt-code-formatting.md).

The core question is: **Which tools should format Java code and check backend source conventions while keeping Java tooling within the Gradle build?**

## Considered Options

1. **Checkstyle and Spotless with Google Java Format** – Use Checkstyle for configured source conventions and Spotless with Google Java Format for Java formatting.
2. **Checkstyle without an automatic formatter** – Enforce selected conventions but leave the remaining formatting to contributors.
3. **A Node.js-based Java formatter** – Add a Java formatting plugin to the existing Node.js formatter toolchain.

## Decision

Use **Checkstyle** for Java source conventions and **Spotless with Google Java Format** for Java formatting.

The configuration is maintained in `apps/api/build.gradle.kts` and `apps/api/config/checkstyle/checkstyle.xml`:

- Java toolchain: 21
- Checkstyle: 14.5.0
- Spotless Gradle plugin: 8.12.0
- Google Java Format: 2.0.0
- Checkstyle errors and warnings both fail their Gradle tasks.
- Spotless formats Java source files and checks that Checkstyle XML files end with a newline.

## Rationale

- **Gradle-native backend tooling:** Java formatting and linting are configured and run with the backend's Gradle build.
- **Separate responsibilities:** Spotless formats code; Checkstyle checks configured conventions.
- **Consistent formatting:** Google Java Format gives contributors one automated Java formatting standard.
- **No Node.js Java formatter plugin:** The backend keeps Java-specific tooling in Gradle, consistent with the boundary described in ADR 0004.
- **Clear failure behavior:** Checkstyle is configured to fail on any warning or error, making violations visible during verification.

## Security Considerations

- **Security objectives (CIA):**
  - **Integrity:** Consistent formatting and strict convention checks make review diffs easier to inspect.
  - **Confidentiality and Availability:** No direct security guarantee is provided by these style tools.
- **Risks and mitigations:**
  - Gradle plugins and formatters run during builds. Their versions are pinned in the build configuration, and dependency updates should be reviewed as build-code changes.
  - Checkstyle checks configured source conventions; it is not a security analyzer and does not replace security tests, dependency scanning, or code review.
  - The `WhitespaceAround` rule allows empty methods and types. This is an explicit configuration exception and should be reconsidered if the Checkstyle rules change.

## Consequences

- **Positive:**
  - Java formatting and linting are available through the backend's Gradle tasks and repository package scripts.
  - The backend uses Java-native build tooling rather than a Node.js Java formatter plugin.
  - Formatting and static convention checks remain separate responsibilities.
- **Negative:**
  - Contributors must maintain the Gradle plugin, formatter, and Checkstyle configuration.
  - The Checkstyle rules cover selected conventions rather than comprehensive static security analysis.
  - Checkstyle XML receives only a final-newline check from Spotless; its rule structure is maintained separately.
