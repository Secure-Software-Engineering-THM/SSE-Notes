# Backend development checks

The backend uses Gradle for Java code quality checks. Run these commands from the repository root:

- `pnpm --filter @SSE-Notes/api format` applies the Java formatter.
- `pnpm --filter @SSE-Notes/api format:check` checks Java formatting without changing files.
- `pnpm --filter @SSE-Notes/api lint` runs Checkstyle on production and test sources.
- `pnpm --filter @SSE-Notes/api check` runs the Gradle verification lifecycle, including formatting, Checkstyle, and tests.
- `pnpm --filter @SSE-Notes/api build` runs the full Gradle build lifecycle and produces the backend artifact.

The repository-level `pnpm format` and `pnpm format:check` commands also include the backend Java formatter. The repository-level `pnpm lint` command includes the backend Checkstyle checks through Turborepo.

Spotless 8.12.0 uses `google-java-format` 2.0.0; Checkstyle 14.5.0 rules are maintained in `config/checkstyle/checkstyle.xml`. These versions are pinned in `build.gradle.kts` and target the project's Java 21 toolchain.

These tools are build-time dependencies that execute as part of Gradle quality tasks and can read the source tree. Review their version updates as build-code changes. Checkstyle enforces source-level conventions; it is not a security analyzer and does not replace security testing or dependency vulnerability scanning.
