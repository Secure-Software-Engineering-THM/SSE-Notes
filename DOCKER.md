# Running SSE-Notes with Docker Compose

Docker Compose builds the API and frontend images from this repository's source. Java, Gradle, Node.js, and pnpm are only needed inside the build containers. The frontend build uses the repository root as its context because this project uses pnpm workspaces.

## Start the application

1. Copy `.env.example` to `.env` and replace both example passwords with local development passwords.
2. From the repository root, run `docker compose up --build`.
3. Open `http://localhost:3000`.

Compose builds Linux images for the project's x86-64 environment. The database data is stored in the named `mariadb_data` volume and survives container rebuilds. The database is on the internal Compose network and is not published to the host. Nginx serves the frontend on localhost port 3000 and forwards `/api/` requests to the API container.

The API connects to MariaDB over the private Compose network. SQL scripts added under `database/init/` are executed only when MariaDB initializes an empty data volume. For ongoing schema changes, add versioned migrations to the backend once the persistence layer and initial schema are defined; rebuilding an image does not reset a populated database volume.

## Security baseline status

The API currently fails closed: all backend routes are denied until the team selects and implements an authentication strategy. CSRF protection and Spring Security's default response headers are enabled; browser login and HTTP Basic are disabled. The backend exposes an Argon2id `PasswordEncoder` bean for a future local-account implementation, but it does not yet register users, authenticate them, or store password hashes. Nginx adds baseline security headers to frontend responses. This local stack has no TLS termination and is not a production deployment configuration.

## Stop the application

- `docker compose down` stops and removes the containers while keeping database data.
- `docker compose down --volumes` also deletes database data. Use this only when intentionally resetting the local database.

The API has JDBC connectivity but the application does not yet define tables or repository code. Authentication services such as Keycloak and a reverse proxy for deployment are not part of this local development stack yet.
