# ADR-001: Monorepo layout

**Status:** Accepted (draft) — 2026-08-16

## Context

The platform has several deployables (control plane, frontend, agent,
infrastructure) that evolve together. The master plan proposes a flat
top-level layout.

## Decision

Single git repository with a top-level structure:

```text
backend/  frontend/  vpn-agent/  infrastructure/  docs/  scripts/
```

- `backend/` — Maven module (single module, see ADR-008).
- `frontend/` — Vite React app.
- `vpn-agent/` — agent source (see ADR-003).
- `infrastructure/` — docker compose, wireguard configs, prometheus,
  grafana, nginx.
- `docs/` — architecture/API/security/deployment/development/operations.
- `scripts/` — provisioning and helper scripts.

## Consequences

- Cross-cutting changes are visible in one PR; versions ship in lockstep.
- Each subproject is independently buildable (mvnw / npm / go build) to avoid
  monorepo tooling overhead.
- CI can run per-path workflows.
