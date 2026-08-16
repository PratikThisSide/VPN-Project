# OpenMesh VPN — Implementation Plan & Phased Roadmap

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Status | Draft — pending approval |
| Principle | One phase at a time; each phase ends with tests + security review + report |

---

## Phase Overview

| # | Phase | Depends on | Exit criteria (acceptance) |
|---|---|---|---|
| 0 | Discovery & architecture | — | DONE — this document set |
| 1 | Project foundation | 0 | App starts; DB + Redis connect; Flyway migrates; health endpoint OK; docker compose up |
| 2 | Authentication & RBAC | 1 | Register/login/refresh/logout E2E; JWT + rotation; Argon2id; rate limiting; auth test suite green |
| 3 | Device management | 2 | Device CRUD; public-key validation; ownership enforcement; keypair never on server |
| 4 | US WireGuard server (real tunnel) | — (parallel track) | Manual `wg` setup on free-tier US VM; client ↔ server handshake verified end-to-end; public IP/DNS/routing verified |
| 5 | Java ↔ agent ↔ WireGuard control | 3,4 | Peer create/delete/status/traffic through agent; config generation; injection tests green |
| 6 | Frontend | 2–5 | Login→connect→download config→status visible; diagnostics screen; QR |
| 7 | Monitoring & health | 5 | Metrics flowing; Prometheus/Grafana dashboards; health scoring; threshold alerts |
| 8 | Smart VPN | 7 | Scoring unit tests; Smart Connect E2E; failover state machine tested |
| 9 | Privacy | 7 | DNS config delivery; leak detection; ad-block DNS mode; kill-switch evaluation report |
| 10 | Advanced | 6,8 | Analytics UI; real-time dashboard; diagnostics v2; split-tunnel research doc |
| 11 | AI (post-networking) | 8,10 | Diagnostics explanation engine using real metrics only; anomaly baseline |
| 12 | Multi-region | 8 | India/Singapore/Germany server profiles added via registry + seed data |

## Phase 1 — Foundation (acceptance)

- [ ] JDK 21 + Maven wrapper build from clean checkout (`./mvnw -q verify`)
- [ ] `docker compose up` starts postgres, redis, prometheus, grafana
- [ ] `GET /actuator/health` → UP with db+redis components
- [ ] Flyway V1 migration applied; `schema_version` correct
- [ ] Structured JSON logging; `traceId` in errors
- [ ] `.env.example` committed; no real secrets anywhere
- [ ] Security headers + CORS baseline present

## Phase 2 — Authentication (acceptance)

- [ ] Integration tests: register → login → refresh → logout → access denied after expiry
- [ ] Refresh rotation + reuse detection tests (reuse → family revoked)
- [ ] Password policy + Argon2id tests; no plaintext in DB dump
- [ ] Rate limit tests (auth brute force)
- [ ] RBAC matrix test: USER cannot call admin endpoints (403)
- [ ] Audit events written for auth outcomes
- [ ] Email verification architecture in place (SMTP integration documented as external dependency)

## Phase 3 — Devices (acceptance)

- [ ] Device API tests incl. ownership (user A cannot see/delete user B's device)
- [ ] Duplicate public key rejected; malformed key rejected (44-char base64url / 32 bytes)
- [ ] No endpoint accepts or returns private keys (assert via tests)
- [ ] Device status transitions on connect/disconnect

## Phase 4 — US WireGuard server (acceptance — REAL, not mocked)

- [ ] Free-tier US VM: Ubuntu 24.04, kernel module, `wg0` up
- [ ] Firewall (security list + host iptables) allows UDP 51820 — documented OCI quirks applied
- [ ] `wg show` shows peer; handshake observed
- [ ] Client verifies: public IP changes, DNS works, upload/download measured
- [ ] NAT/firewall quirks (and any OCI-specific silent drops) resolved and documented
- [ ] No Java code required for this phase — pure networking milestone

## Phase 5 — Java ↔ Agent control (acceptance)

- [ ] Agent binary builds; registers with control plane (token shown once, hashed)
- [ ] API → task queue → agent → wg: peer create/delete/disable E2E on the real server
- [ ] `wg show` stats surfaced via `/vpn/status`
- [ ] Config generation matches client import (client connects!)
- [ ] Command-injection test matrix green (THREAT_MODEL §4)
- [ ] Agent heartbeat + task idempotency tests

## Phase 6 — Frontend (acceptance)

- [ ] Login/register flows; token refresh without UX break
- [ ] Server list + Smart Connect button → connect → config download + QR
- [ ] Dashboard: status, server, country, latency, packet loss, duration, up/down
- [ ] Devices CRUD; diagnostics screen
- [ ] Component tests for critical flows (Vitest)

## Phase 7 — Monitoring (acceptance)

- [ ] Agent metrics → control plane → Prometheus scrape verified
- [ ] Grafana dashboards (control plane + VPN server) load with real data
- [ ] Health scoring unit tests with fixture weights
- [ ] Server transitions (ONLINE→DEGRADED→OFFLINE) triggered by real thresholds
- [ ] Health-detection latency measured ≤ 30 s (target, measured — not assumed)

## Phase 8 — Smart VPN (acceptance)

- [ ] Scoring unit tests: deterministic output for fixture metrics; weight config honored
- [ ] Smart Connect picks expected server in fixture tests
- [ ] Failover: server marked OFFLINE → next connect selects replacement; reconnect UX honest
- [ ] Selection time measured < 2 s (target, measured)

## Phase 9 — Privacy (acceptance)

- [ ] Client config delivers VPN DNS; custom DNS providers selectable (Cloudflare/Google/Quad9/custom)
- [ ] DNS leak + IPv6 leak checks in diagnostics
- [ ] Ad/tracker blocking via DNS blocklist mode (no MITM) — server-side dnsmasq option + per-user toggle
- [ ] Kill switch: per-platform feasibility report; implement only what is safe (ADR-009)

## Phase 10 — Advanced (acceptance)

- [ ] Usage analytics UI (privacy-respecting aggregation)
- [ ] Real-time admin board via WebSocket (feature-gated)
- [ ] Diagnostics v2 (jitter, IPv6, DNS routing checks)
- [ ] Split tunneling: research doc + platform-safe subset if any

## Phase 11 — AI assistant (acceptance)

- [ ] Backend gathers ONLY real metrics; assistant never invents values
- [ ] Explanation endpoints unit tested with fixture diagnostics
- [ ] Anomaly detection: baseline + z-score on latency/packet loss; alerting

## Phase 12 — Multi-region (acceptance)

- [ ] Seed data for IN/SG/DE added; selection works per country
- [ ] No business-logic duplication per region; registry-only change

## Cross-cutting gates

- Every phase: `mvn verify` green (backend), `npm run lint && npm test` (frontend), ArchUnit green, security review section in phase report, docs updated.
- No phase proceeds without the previous phase's acceptance criteria met.
- Real-VPN claims only after Phase 4/5 acceptance — no mock pretends to be a tunnel.
