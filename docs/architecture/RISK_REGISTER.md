# OpenMesh VPN — Risk Register & Architecture Review

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Status | Draft — pending approval |
| Method | Architecture review against HLD/LLD; STRIDE cross-check |

---

## 1. Architecture Review Findings

The design was reviewed against the master requirements. Findings:

| # | Finding | Verdict | Resolution |
|---|---|---|---|
| A1 | Control/data plane separation | PASS | Mandatory and enforced: control plane never runs `wg` directly; agent owns mutations (ADR-002/003) |
| A2 | No custom protocol/crypto | PASS | WireGuard data plane; Argon2id/JWT standard; no homebrew primitives |
| A3 | Provider-agnostic | PASS | `CloudProvider` interface; first impl ManualServerProvider; no provider SDKs |
| A4 | Free-tier honesty | PASS | OCI Always Free documented with real limits (incl. June 2026 halving); no unlimited claims |
| A5 | Command injection | PASS (design) | No shell, arg arrays, allowlists, VOs; enforced by tests (THREAT_MODEL §4) |
| A6 | Key management | PASS | Private keys client-generated; server stores public keys only (ADR-004) |
| A7 | Concurrency (address allocation) | PASS | Unique (server_id, vpn_address) + transaction retry |
| A8 | Failover honesty | PASS | Server-side states separated from client reconnect; no fake migration (HLD §9) |
| A9 | Privacy by design | PASS | Minimal telemetry, retention, user toggle; no browsing data |
| A10 | Observability | PASS | Micrometer/Prometheus/Grafana; structured logs |
| A11 | Single-language temptation | RISK | Agent in Go adds a language (ADR-003) — accepted with rationale; Java fallback documented |
| A12 | Redis as source of truth | PASS | Redis is cache/state only; Postgres is system of record |
| A13 | Email delivery dependency | OPEN | Verification/password reset need SMTP; architecture in place, provider external (Phase 2) |
| A14 | Docker daemon not running on dev machine | BLOCKER (Phase 1) | User must start Docker Desktop |
| A15 | Java 11 only; Maven missing | BLOCKER (Phase 1) | JDK 21 + Maven wrapper/install required (see report) |
| A16 | Repo nesting (project inside home-directory git repo) | ACTION | `git init` in project folder; standalone repo |

## 2. Risk Register

| ID | Risk | L | I | Score | Mitigation | Owner |
|---|---|---|---|---|---|---|
| R1 | Agent token compromise → peer control | M | H | H | TLS, hashed storage, IP allowlist, rotation, audit; mTLS roadmap (ADR-002) | Security |
| R2 | Command injection via admin server fields | M | H | H | VO validation, arg arrays, no shell; injection test matrix | Security |
| R3 | Free-tier VM reclaimed/offline (OCI policy) | H | M | M | Monitoring surfaces outage; multiple regions later; honest docs | Ops |
| R4 | Ampere capacity ("out of host capacity") at signup | H | M | M | E2.1.Micro AMD fallback shape documented | Ops |
| R5 | OCI silent WireGuard drops (security list + iptables reject) | H | M | M | Documented fix in VPN_SERVER.md; tested in Phase 4 | Networking |
| R6 | JWT secret or agent token committed to Git | M | H | H | `.env.example` only; pre-commit secret scanner; code review | Security |
| R7 | Concurrency: two requests allocate same VPN address | L | M | M | Unique constraint + retry (LLD §7) | Backend |
| R8 | Health data staleness → wrong Smart Connect pick | M | M | M | Freshness decay in scoring; staleness penalty | Backend |
| R9 | Rate-limit bypass via distributed agents/IP rotation | M | M | M | Principal-bound limits + per-IP; Redis shared counter | Backend |
| R10 | Postgres growth from metrics/events | M | M | M | Retention jobs (DATABASE_SCHEMA §3) | Backend |
| R11 | WireGuard client config confusion (multi-server) | M | L | L | Device-scoped configs; clear statuses; reconnect guidance | UX |
| R12 | IPv6 leaks on clients | M | M | M | IPv6 handling documented; leak check in diagnostics | Networking |
| R13 | Dependency supply-chain | L | M | M | Pinned versions, Central-only, SBOM, dependency-check (DEPENDENCIES.md) | DevOps |
| R14 | Home repo pollution (user's C:\Users\prati git repo) | H | L | M | Standalone `.git` in project dir; .gitignore | DevOps |
| R15 | Claimed-but-untested VPN behavior | M | H | H | Phase 4/5 acceptance = real tunnel; no mocks pretend | QA |

L = likelihood, I = impact, Score = combined (H/M/L).

## 3. Open Decisions (for approval)

1. **vpn-agent language: Go (recommended, wgctrl-go) vs Java fallback** — see
   ADR-003. User approval requested.
2. **Refresh token transport**: httpOnly cookie (recommended) vs Authorization
   header — ADR-005.
3. **Email verification**: real SMTP in MVP, or deferred with architecture in
   place? (default: deferred, documented).
4. **Go toolchain installation** (if Go agent approved) — winget install,
   requires user consent.
5. **JDK 21 install method**: winget (Temurin 21 LTS) — requires user consent.
