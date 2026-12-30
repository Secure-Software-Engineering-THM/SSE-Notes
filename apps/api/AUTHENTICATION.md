# Backend authentication and authorization

The API uses local accounts, Spring Security and signed JWT access tokens.
The browser and API share an origin through Nginx. React integration is a
separate task.

## Token lifecycle

- Login verifies the password with Argon2id and returns a five-minute access
  JWT. Send it as `Authorization: Bearer <accessToken>`.
- A random refresh token is stored in the `SSE_REFRESH` HttpOnly cookie.
  Only its SHA-256 hash is stored in MariaDB. The cookie is scoped to
  `/api/auth`, uses SameSite=Lax and is Secure when `AUTH_COOKIE_SECURE=true`.
- Refresh rotates the token in a transaction. The token family expires seven
  days after login. Reusing an already used token revokes the family. Serialize
  refresh requests in the client to avoid treating parallel refreshes as replay.
- Logout revokes the presented refresh family and clears the cookie. Password
  reset revokes all refresh tokens for the account.
- **Access JWTs remain valid until expiry**, including after logout or password
  reset. The decoder allows 30 seconds of clock skew. Immediate revocation
  would require a state check or a denylist on each request. The API currently
  validates JWTs locally and does not check the account on every request.
  The `/me` endpoint also checks the current account status.

JWTs use HS256 with a private random key of at least 32 bytes, provided as
base64 in `AUTH_JWT_SECRET`. The API refuses to start with an absent or invalid
key. The decoder checks the signature, issuer, audience, expiry, issued-at and token
purpose. It requires an explicit issued-at claim and rejects tokens with a
lifetime longer than five minutes or an issued-at more than 30 seconds in the
future. Keep the key stable across API instances and restarts. Rotating it
invalidates outstanding access tokens. Use a secret manager and HTTPS in a
deployment. A shared HMAC key allows every holder to sign tokens, so use an
asymmetric issuer and public verification keys if independent services need
to validate tokens.

## Local Docker setup

Copy `.env.example` to `.env`, replace the database passwords and generate
a key with `openssl rand -base64 32`. Put the result in
`AUTH_JWT_SECRET` in `.env`. Never commit `.env` or the key. Run
`docker compose up -d --build` from the repository root. Mailpit is available
at `http://localhost:8025`.

The Compose configuration passes `AUTH_JWT_SECRET`, `AUTH_COOKIE_SECURE`,
`AUTH_PUBLIC_BASE_URL`, `AUTH_SMTP_HOST`, `AUTH_SMTP_PORT` and
`AUTH_MAIL_FROM` to the API. Local defaults use HTTP, Mailpit and a
non-Secure cookie. For HTTPS deployments set `AUTH_COOKIE_SECURE=true`,
configure a trusted public origin and an authenticated TLS SMTP service.
Configure Spring Mail authentication and TLS properties through deployment
configuration. Never expose Mailpit publicly.

## API contract

All paths are relative to the application origin. Obtain a CSRF token from
`GET /api/auth/csrf` and retain the returned cookie. Send the returned
`token` in the header named by `headerName` on every auth POST, including
login, refresh and logout. Other API operations require a bearer token and
do not accept cookies as authentication. Keep the access token in memory and
refresh it when needed.

An authenticated bearer request can clear the previous CSRF cookie, as observed
for `GET /api/auth/me`. Before a subsequent auth POST, fetch
`GET /api/auth/csrf` again without an Authorization header and use the returned
token with the current cookie. Do the same after login and logout. The cookie
is HttpOnly, so the client reads the token from the JSON response. Omit the
Authorization header on CSRF, login, refresh and logout requests.

Cookie-auth endpoints use a separate security filter chain with CSRF
protection. A bearer header does not bypass that protection and is ignored
on those endpoints. Successful login and logout delete the CSRF cookie.
Fetch a new token from `GET /api/auth/csrf` before the next auth POST.
The bearer-only chain does not use cookies for authentication and denies
unconfigured routes. Any new cookie-authenticated route must be added to the
CSRF-protected chain.

`AUTH_COOKIE_SECURE` controls the Secure attribute on the CSRF and refresh
cookies. Use `false` for local HTTP development and `true` for HTTPS
deployments. With `true`, browsers generally send these cookies only over
HTTPS.

- `POST /api/auth/register` accepts `{"email":"user@example.com"}` and returns 202. A verification link is sent for a pending account.
- `POST /api/auth/register/confirm` accepts
  `{"token":"...","password":"..."}` and returns 204.
- `POST /api/auth/login` accepts JSON `{"email":"user@example.com","password":"..."}`.
  Query parameters and form-encoded bodies are rejected. It returns 200 with
  `accessToken`, `tokenType` and `expiresIn` in seconds, and sets the refresh cookie.
- `POST /api/auth/refresh` uses the refresh cookie and returns the same
  response shape with a rotated cookie, or 401 if the token is invalid.
- `POST /api/auth/logout` revokes the refresh family and returns 204.
- `GET /api/auth/me` requires a bearer token and returns the account ID and
  email, or 401.
- `POST /api/auth/password/forgot` accepts `{"email":"user@example.com"}`
  and returns 202 for both existing and unknown accounts.
- `POST /api/auth/password/reset` accepts `{"token":"...","password":"..."}`
  and returns 204.

JSON requests use `Content-Type: application/json`. Invalid or expired email
tokens return 400, invalid CSRF tokens return 403 and rate limits return 429.
Email links point to `/auth/confirm#token=...` and `/auth/reset#token=...`.
The frontend must read the fragment, remove it from the address bar and submit
the token with the new password. Opening the link alone changes nothing.

## Database and security

Flyway applies versioned migrations at startup. V1 contains the existing
account, email token and rate-limit schema, and V2 adds refresh tokens. V1 is
unchanged for installations that already applied the session implementation.
Its legacy Spring Session tables remain in place and are unused. Review and
remove them in a separate migration only after checking deployment history.
Existing session cookies cannot authenticate with this implementation, so
users must sign in again. Do not delete the database volume to fix a migration
checksum error.

Passwords use Argon2id and accept 15 to 128 Unicode code points.
Spring Security generates a fresh 16-byte random salt for each encoding.
The encoded hash contains the salt and parameters, so no separate salt column
is needed. The configuration uses 19 MiB memory, two iterations and
parallelism one. A regression test checks distinct salts for the same password.

The local blocklist is stored in
`src/main/resources/security/password-blocklist.txt`. It rejects exact matches
case-insensitively. It is a small curated list, not a comprehensive breach
corpus. Maintain it and evaluate a privacy-preserving compromised-password
service before public deployment. Email verification and reset
tokens are random, hashed, expire after 30 minutes and are consumed once.
Email delivery uses a bounded in-process queue after commit and is best effort.
Request another link if delivery fails.

Application rate limits use fixed windows in MariaDB. They can temporarily
block a targeted identifier or the global action budget. Nginx additionally
limits authentication requests by peer address, with a stricter login limit.
Clients sharing an address share the limit. Behind another reverse proxy,
configure real IP handling only for trusted proxy addresses or all clients
will share the proxy's limit. Tune limits and monitoring for the deployment. Never log passwords, tokens, cookies or complete email links.

Nginx access logs omit query strings and request headers. Do not send secrets
in URLs even when access logging is restricted. Error logs and other proxies
may still record request details. The application rejects query parameters on
login. Review logging at every deployment layer.

All routes are denied by default except the explicitly configured auth routes.
`NoteAuthorization.isOwner` compares the verified JWT subject with a trusted
stored owner ID. Future note endpoints must enforce ownership on every
operation, preferably by querying with both the note ID and the authenticated
account ID. Never trust a client-supplied owner ID. No note endpoints or
sharing rules are implemented here.

## Verification

From the repository root, run the isolated integration tests with Docker:

```bash
docker compose -p sse-notes-auth-test -f compose.auth-test.yaml up --build --abort-on-container-exit --exit-code-from api-test
docker compose -p sse-notes-auth-test -f compose.auth-test.yaml down
```

The test Compose file uses an ephemeral MariaDB instance and test-only
credentials. The lifecycle test covers registration, CSRF, login, refresh
rotation and replay, concurrent refresh, password reset, logout, CSRF failures
and invalid JWT claims. The Compose test also starts a private Mailpit instance
and checks delivery of verification and reset emails. Mailpit delivery tests
run when `TEST_MAILPIT_URL` is set with the corresponding SMTP variables.
When running Gradle directly, the tests use Testcontainers unless
`TEST_DATABASE_URL`, `TEST_DATABASE_USERNAME` and `TEST_DATABASE_PASSWORD`
are supplied. Review the remaining access-token validity window before
deployment.

Token rotation, revocation and token consumption use read-committed
transactions with row locks. This avoids stale snapshot conflicts when
requests race. Mockito is attached as a test JVM agent for reliable inline
mocking on Java 21.
