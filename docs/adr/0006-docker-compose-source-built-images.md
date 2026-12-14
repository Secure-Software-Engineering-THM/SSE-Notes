# ADR 0006: Build Application Images from Repository Source with Docker Compose

- **Status:** Proposed
- **Date:** 2026-12-13
- **Context:** Docker Compose environment, Frontend (`apps/web`), Backend (`apps/api`), MariaDB, cross-platform development

## Context and Problem Statement

The project needs a containerized environment that team members and the instructor can build and run without installing the frontend and backend build toolchains directly on their host machines.

Team members use Windows on x86-64 systems. The instructor plans to build and run the project on Linux on an x86-64 system. Both environments must build and run Linux containers for the x86-64 architecture. Windows hosts must use Docker in Linux container mode.

Application images must be built from the current repository source. Changes to source code or Dockerfiles must be included when the images are rebuilt. The database must run as a separate service and preserve its data across application image rebuilds. SQL initialization scripts may be provided by the repository, but rebuilding an image must not unexpectedly reset an existing database.

The core question is: **How should the project provide a portable container environment that builds the application from the current source, keeps build tools inside containers, and preserves database data?**

## Considered Options

1. **Build application images from the local repository with Docker Compose** – Use Dockerfiles to build the frontend and backend from repository source, and run them with MariaDB as a separate service.
2. **Pull prebuilt application images from a registry** – Publish application images separately and have contributors and the instructor pull those images.
3. **Mount source code into development containers or build applications on the host** – Run tools from development containers with source bind mounts, or install the required toolchains on each host.

## Decision

Chosen option: **Option 1 — Build application images from the local repository with Docker Compose.**

The frontend and backend images are built from their Dockerfiles and repository source. Docker Compose also starts MariaDB as a separate service. Upstream base images and build dependencies are pulled from their respective registries as needed; the application images themselves are built from the current checkout.

The source code is copied into the application images during the Docker build. The source tree is not mounted into running application containers. After changing application source or Dockerfiles, contributors rebuild the images with `docker compose up --build`. The MariaDB data directory is stored in the named `mariadb_data` volume. SQL initialization files, when present, are mounted read-only and are run by MariaDB only when it initializes an empty data directory.

The target container platform is Linux on x86-64 (`linux/amd64`). ARM builds are not required. The current Compose configuration does not explicitly set `platform: linux/amd64`; Docker therefore selects the platform based on the Docker host. This matches the project’s stated target as long as Windows hosts use Docker’s Linux container mode.

### Rationale

- **No host build-toolchain requirement:** Java, Gradle, Node.js, and pnpm are provided by the image build stages rather than being required on the instructor’s or contributors’ host systems.
- **Changes are included in built images:** Rebuilding from the repository uses the current source and Dockerfile contents, so application images do not silently remain tied to an older published application image.
- **Consistent workflow across x86-64 hosts:** Contributors and the instructor use the same Compose configuration on Windows and Linux x86-64 systems.
- **Separation of application and data:** Application images can be rebuilt while MariaDB data remains in its named volume.
- **Reviewable build inputs:** Dockerfiles, Compose configuration, workspace lockfile, Gradle wrapper, and database initialization scripts are kept with the repository.

## Security Considerations

- **Security Objectives (CIA):**
  - **Confidentiality:** The API and database do not publish host ports; the frontend is bound to `127.0.0.1`. Database credentials are supplied through the local `.env` file, which must not be committed.
  - **Integrity:** Application images are built from reviewed repository source. The build runs the configured formatting and lint checks before producing the application images. The pnpm lockfile and Gradle wrapper provide controlled dependency resolution inputs.
  - **Availability:** MariaDB data survives application image rebuilds in a named volume. Initial image builds require access to registries and dependency repositories.

- **Risks & Mitigations:**
  - **Supply-chain risk from base images and downloaded dependencies:** Base images and dependencies are external inputs. Their version changes must be reviewed; the pnpm lockfile and Gradle wrapper are committed. Base image digests are not currently pinned.
  - **Credential exposure:** `.env` values must remain local and must not be committed. `.env.example` contains placeholders, not credentials for shared or production systems.
  - **No transport encryption for this local stack:** The Compose environment does not provide TLS termination. The frontend is exposed only on loopback, and this configuration is for local development and review, not direct production deployment.
  - **Authentication is not complete:** The API currently denies routes by default while an authentication strategy is pending. Keycloak is not part of this Compose stack.
  - **Database initialization is not a migration mechanism:** Initialization scripts run only for an empty MariaDB data directory. Later schema changes require a migration strategy; rebuilding application images does not reset or migrate an existing database.

## Consequences

- **Positive:**
  - Contributors and the instructor can build the application images from the repository without installing Java, Gradle, Node.js, or pnpm on the host.
  - Source changes are included after an explicit image rebuild.
  - Application runtime and database storage are separated.
  - The same Compose entry point is used on the intended Windows and Linux x86-64 hosts.

- **Negative:**
  - Initial builds and rebuilds can take time and require network access for base images and dependencies.
  - Running containers do not automatically receive source changes; contributors must rebuild the affected image.
  - The named database volume persists across rebuilds, and initialization scripts do not run again for a populated volume.
  - The x86-64 target is not explicitly pinned in Compose; Windows hosts must use Linux container mode.
  - This local stack has no TLS termination, completed authentication flow, Keycloak service, or production deployment configuration.
