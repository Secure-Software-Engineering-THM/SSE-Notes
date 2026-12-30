# Backend code quality

The backend keeps Java formatting and static style checks in Gradle. Formatting and linting are separate tasks and use pinned tool versions from `build.gradle.kts`.

## Tools and configuration

| Tool                     | Purpose                                                                            | Configuration                      |
| ------------------------ | ---------------------------------------------------------------------------------- | ---------------------------------- |
| Spotless 8.12.0          | Formats Java source and applies the configured end-of-file check to Checkstyle XML | `build.gradle.kts`                 |
| Google Java Format 2.0.0 | Formats Java source files                                                          | `build.gradle.kts`                 |
| Checkstyle 14.5.0        | Checks Java source and test code against project conventions                       | `config/checkstyle/checkstyle.xml` |

Spotless targets Java files under `src/**/*.java`. Its `checkstyleXml` target applies `endWithNewline()` to XML files under `config/checkstyle/**/*.xml`; it does not replace or format the Checkstyle rules themselves.

Checkstyle currently checks for issues such as tab characters, missing final newlines, wildcard imports, spacing and brace conventions, unused imports, and declarations that violate the configured naming or structure rules. Checkstyle errors and warnings both fail their Gradle tasks (`maxErrors = 0`, `maxWarnings = 0`).

The Java toolchain is Java 21. Keep tool and rule changes in `build.gradle.kts` and `config/checkstyle/checkstyle.xml`, and review those files as build configuration because Gradle plugins run during the build.

## Commands

Run these commands from the repository root:

| Command                                     | Effect                                                                         |
| ------------------------------------------- | ------------------------------------------------------------------------------ |
| `pnpm --filter @SSE-Notes/api format`       | Applies Spotless formatting to Java files and the configured XML newline rule. |
| `pnpm --filter @SSE-Notes/api format:check` | Checks formatting without modifying files.                                     |
| `pnpm --filter @SSE-Notes/api lint`         | Runs Checkstyle for production and test sources.                               |
| `pnpm --filter @SSE-Notes/api check`        | Runs Gradle verification, including formatting, Checkstyle, and tests.         |
| `pnpm --filter @SSE-Notes/api build`        | Runs the Gradle build and creates the backend artifact.                        |

At the monorepo root, `pnpm format` and `pnpm format:check` also run Oxfmt for supported repository files. `pnpm lint` runs the workspace lint tasks through Turborepo, including the API Checkstyle task.

## Security scope

These tools enforce formatting and selected source conventions. They are not security analyzers and do not replace security tests, dependency vulnerability scanning, or code review. Review version changes to the Gradle plugins and formatter as build-code changes.

## Authentication

See [AUTHENTICATION.md](AUTHENTICATION.md) for the backend API contract, database migrations and security configuration.
