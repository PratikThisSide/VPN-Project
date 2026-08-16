# ADR-004: WireGuard key management

**Status:** Accepted (draft) — 2026-08-16

## Context

WireGuard associates a public key with each peer. The private key must never
leave the client. The control plane must not be able to impersonate a device.

## Decision

- **Keypairs are generated client-side** (official WireGuard clients,
  `wg genkey`, or frontend `@noble/curves` X25519 for app-managed flows).
- The API accepts **public keys only** (`POST /api/v1/devices`), validated as
  base64url/32-byte.
- The server stores only public keys. No private-key column exists in the
  schema (DATABASE_SCHEMA.md), no private-key endpoint exists in the API.
- Config generation embeds only the *server's* public key + client's
  address/subnet/DNS — standard WireGuard semantics.

## Consequences

- Server compromise cannot forge clients or decrypt tunnels.
- Fan-out configs for "app-managed" keys need client-side key handling
  (frontend cryptography for X25519 via audited library, or OS WireGuard
  import) — documented in Phase 6 scope.
- Slightly more user friction: import config into the WireGuard app.