# ADR-005: Authentication tokens

**Status:** Accepted (draft) — 2026-08-16

## Context

SPA + REST needs a stateless access mechanism with revocable sessions.

## Decision

- **Access token**: JWT (HS256, secret ≥ 256 bits from env), 15 min TTL,
  claims `sub, role, dev`. Sent as `Authorization: Bearer`. Redis denylist
  covers post-logout remainder.
- **Refresh token**: opaque 256-bit random, stored **hashed (SHA-256)** in
  Postgres, delivered in an `HttpOnly; Secure; SameSite=Strict` cookie on the
  `/api/v1/auth` path. 30-day expiry, **rotation on every refresh** with a
  family ID and **reuse detection** (detected reuse revokes the whole family).
- Password hashing: Argon2id (Spring Security Crypto).
- Rate limiting: Redis sliding window, per IP + principal.

## Alternatives considered

- JWT for refresh: rejected — no server-side revocation without denylists.
- Access in cookie only: rejected — CSRF surface for a token API without
  benefit; Bearer + refreshing cookie minimizes CSRF (cookie path-limited),
  and SameSite=Strict covers it.

## Consequences

- Server-side revocation of sessions (logout/compromise) works.
- Cookie CSRF risk limited to the refresh endpoint; SameSite=Strict + path
  scoping mitigates.
- Client needs a refresh interceptor (frontend infra, Phase 6).