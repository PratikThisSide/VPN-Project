# ADR-002: Agent ↔ control-plane communication

**Status:** Accepted (draft) — 2026-08-16

## Context

The control plane must command WireGuard on remote VPN servers. Exposing a
privileged WireGuard API to the public Internet is unacceptable. Server
credentials must never sit in the control plane.

## Decision

The agent is always the **outbound HTTPS client** to the control plane:

- `GET /internal/agent/v1/tasks` (poll, 5 s, jittered, backoff)
- `POST /internal/agent/v1/tasks/{id}/result`
- `POST /internal/agent/v1/heartbeat`
- `POST /internal/agent/v1/metrics`

Authentication: per-agent high-entropy bearer token, hashed at rest, shown
once at registration, rotatable. Defense in depth: TLS, IP allowlist on the
internal endpoint, audit of auth failures.

## Alternatives considered

- Control plane → agent SSH command execution: rejected — stores server
  credentials centrally; violates key-management principles.
- Public agent management API: rejected — expands attack surface.
- mTLS: deferred to roadmap (PKI burden); bearer + allowlist accepted for MVP.

## Consequences

- No inbound ports required on VPN servers (NAT/firewall friendly).
- Command latency bounded by poll interval (~5 s) — acceptable for peer
  management; documented.
- Control plane holds no server SSH keys.
