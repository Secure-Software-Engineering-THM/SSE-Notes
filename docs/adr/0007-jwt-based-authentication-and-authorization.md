# ADR 0007: JWT-Based Authentication and Authorization

- **Status:** Proposed
- **Date:** 2026-12-30
- **Context:** Backend (`apps/api`), Spring Security, MariaDB

## Context and Problem Statement

The notes application requires secure registration, authentication
and authorization. The backend must identify users and enforce
access restrictions on their notes.

The authentication mechanism should support efficient request
validation, secure token renewal, password resets and logout.

## Considered Options

1. **Database-backed sessions** – Store authentication state in
   MariaDB and identify clients through session cookies.
2. **JWT access tokens with rotating refresh tokens** – Validate
   signed access tokens locally and store hashed refresh tokens
   in MariaDB.
3. **External identity provider** – Delegate authentication to
   Keycloak using OpenID Connect.

## Decision

Chosen option: **Option 2 — JWT access tokens with rotating refresh tokens.**

### Rationale

- **Performance:** Access-token validation does not require a
  database lookup for each request.
- **Security:** Short-lived access tokens and rotating refresh
  tokens limit the impact of token theft.
- **Maintainability:** Spring Security provides JWT validation
  and integrates with the existing Spring Boot backend.

## Security Considerations

- **Security Objectives (CIA):**
  - **Confidentiality:** Passwords are hashed with Argon2id.
    Refresh tokens are stored in HttpOnly cookies and hashed
    in the database.
  - **Integrity:** JWT signatures, issuer, audience, expiry
    and token purpose are validated.
  - **Availability:** Local JWT validation reduces database
    dependency during access-token validation.

- **Risks & Mitigations:**
  - **Token theft:** Use short-lived access tokens, HTTPS,
    secure cookies and refresh-token rotation.
  - **Replay:** Reuse of a refresh token revokes its family.
  - **Signing-key exposure:** Supply a random secret through
    deployment configuration and rotate it if compromised.
  - **Delayed revocation:** Access tokens remain valid until
    expiry. Limit their lifetime to five minutes.
  - **Cross-site requests:** Require CSRF protection for
    authentication endpoints that accept cookie credentials.
  - **Unauthorized access:** Enforce ownership checks for
    every note operation.
  - **Credential exposure:** Accept login credentials in a JSON body and
    reject query parameters. Omit query strings and request headers from
    Nginx access logs. Other logs may still contain request details.
    Use HTTPS to protect credentials in transit.
  - **Password storage:** Argon2id generates a random 16-byte salt for
    each encoding. The encoded hash includes the salt. A local blocklist
    rejects common passwords and requires maintenance.
  - **Token validation:** Require an issued-at claim. Reject access tokens
    with a lifetime over five minutes or an issued-at time more than 30
    seconds in the future.
  - **Request abuse:** Supplement application limits with Nginx limits
    per peer address. Configure trusted client IP handling when another
    reverse proxy is introduced.
  - **Concurrent token operations:** Use row locks and read-committed
    transactions to handle refresh-token rotation and replay detection.

## Consequences

- **Positive:**
  - Access-token validation does not require a database lookup.
  - Refresh tokens can be revoked independently.
  - The implementation fits the existing Docker Compose stack.

- **Negative:**
  - Token rotation requires persistent database state.
  - Logout cannot immediately invalidate issued access tokens.
  - Signing-key management and refresh-token cleanup add
    operational responsibilities.
