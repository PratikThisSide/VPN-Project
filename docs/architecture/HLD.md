# OpenMesh VPN — High-Level Design (HLD)

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Status | Draft — pending approval |
| Author | OpenMesh VPN architecture team |
| Related docs | LLD.md, THREAT_MODEL.md, DATABASE_SCHEMA.md, API_SPEC.md, IMPLEMENTATION_PLAN.md, ADR/ |

---

## 1. Purpose

OpenMesh VPN is an open-source, cloud-native VPN management platform. It is a
**control plane** that manages a fleet of **WireGuard** VPN servers (the data
plane). It is *not* a VPN protocol implementation and never will be: WireGuard
is the tunnel; OpenMesh manages it.

This document describes the overall system at a level that a new engineer can
understand within 15 minutes, and that reviewers can use to challenge
fundamental decisions.

## 2. Goals and Non-Goals

### 2.1 Goals

- Manage users, devices, and WireGuard peers through a clean REST API and React dashboard.
- Provision and operate VPN servers in multiple geographic regions with a provider-agnostic model.
- Provide Smart Connect (automatic best-server selection) based on measured health metrics.
- Privacy by design: minimize stored data, never store WireGuard private keys or passwords.
- Observability via Prometheus/Grafana and structured logging.
- Run development and an initial real VPN region (United States) at near-zero infrastructure cost.
- Be extensible: India, Singapore, Germany, and more regions must be additive, not structural, changes.

### 2.2 Non-Goals (explicit)

- No custom VPN protocol or custom cryptography (WireGuard handles both).
- No HTTPS MITM for ad-blocking (DNS-level blocking only).
- No fake "unlimited free" claims: free tiers have hard limits (see docs/deployment/VPN_SERVER.md and docs/architecture/DEPENDENCIES.md).
- No seamless live connection migration on failover in the MVP (see §9).
- No Kubernetes in the MVP (Docker Compose is sufficient; K8s only when justified).
- No client kill switch in the MVP unless a platform-safe implementation exists (see ADR-009).

## 3. Architecture Principles

1. **Control plane / data plane separation is mandatory.** Java/Spring Boot never touches packet forwarding; WireGuard never manages users.
2. **No custom crypto.** Use established primitives only (Argon2id for passwords, JWT via `jjwt`, X25519/Curve25519 via official WireGuard tools).
3. **Infrastructure boundaries are interfaces.** Database, Redis, WireGuard, cloud providers, metrics — all behind interfaces so they can be swapped without touching business logic.
4. **Command execution is controlled.** No shell, no string-built commands from user input. Allowlists + argument arrays + timeouts (see LLD §6).
5. **Minimize stored data.** Telemetry is opt-in configurable; audit events are purpose-bound.
6. **Deterministic, testable algorithms.** Server selection and health scoring are pure functions with configurable weights.
7. **Provider-agnostic.** `CloudProvider` abstraction; first implementation is a manual server.

## 4. System Context

```text
                    ┌─────────────────────────────────────────────┐
                    │                  Users                       │
                    │   Windows / macOS / Linux / Android client   │
                    └──────────────────┬──────────────────────────┘
                                       │ WireGuard tunnel (UDP 51820)
                                       │
        ┌──────────────────────────────┴──────────────────────────────┐
        │                        VPN Servers (Data Plane)              │
        │   WireGuard kernel module  +  OpenMesh vpn-agent            │
        │   (encryption, packet transport, routing)                   │
        └──────────────────────────────┬──────────────────────────────┘
                                       │ HTTPS (agent outbound only)
                                       │
┌──────────────────────────────────────┴────────────────────────────────────────┐
│                          Control Plane (Spring Boot)                          │
│  Auth · Users · Devices · Peer mgmt · Server registry · Smart Connect ·       │
│  Diagnostics · Analytics · Admin · Audit                                      │
└──────────────┬───────────────────────────────┬────────────────────────────────┘
               │ HTTPS / WSS                     │ scrape
┌──────────────▼──────────────┐   ┌──────────────▼──────────────┐
│ PostgreSQL                  │   │ Prometheus ──► Grafana      │
│ Redis                       │   │ (metrics via control plane) │
│ (Docker Compose locally)    │   └─────────────────────────────┘
└─────────────────────────────┘
```

**Key invariant:** the agent connects *outbound* to the control plane. No
privileged WireGuard management surface is ever exposed to the public
Internet.

## 5. Components

### 5.1 Backend (control plane) — `backend/`

Spring Boot 3.5 / Java 21, modular hexagonal architecture:

| Module (package group) | Responsibility |
|---|---|
| `api` | REST controllers, DTOs, validation, exception mapping, OpenAPI |
| `application` | Use cases / orchestration, ports, security policy |
| `domain` | Entities, value objects, domain services, domain exceptions |
| `infrastructure` | JPA, Redis, Flyway, JWT, command executor, agent client, metrics, config |

Feature areas: auth, users, devices, vpn (peers/servers/connect), health,
selection (Smart Connect), diagnostics, analytics, admin, audit, privacy.

### 5.2 Frontend — `frontend/`

React 19 + TypeScript + Vite. Screens: Login, Register, Dashboard, Servers,
Smart Connect, Devices, Connection details, Diagnostics, Privacy, Usage,
Settings, Admin dashboard. SPA that talks only to the control plane API.

### 5.3 vpn-agent — `vpn-agent/`

Lightweight process on each VPN server. Handles WireGuard operations,
peer status collection, system metrics, health reporting, and task execution.
Communicates with the control plane over HTTPS (outbound polling). See
ADR-002/003.

### 5.4 Infrastructure — `infrastructure/`

Docker Compose stack for local dev: PostgreSQL, Redis, Prometheus, Grafana,
Nginx (reverse proxy for dev). WireGuard itself runs on the Linux VPN
server (not in Docker for the MVP — it needs the host kernel module).

### 5.5 Scripts — `scripts/`

Setup, provisioning, helper scripts.

## 6. Data Flow — End-to-End Example

**User connects (Smart Connect):**

```text
1. User clicks Connect in dashboard (device has pre-generated WG keypair, only
   the public key was sent to the control plane).
2. Frontend POST /api/v1/vpn/connect {deviceId, countryPreference}.
3. Selection service scores ONLINE servers in preferred country (weights from
   config), picks the best, returns it.
4. Peer service allocates a VPN address from the server's subnet, creates the
   peer record (status PENDING).
5. Command is queued for the server's agent (DB/Redis task queue).
6. Agent polls tasks, applies `wg set` via wgctrl-go (or validated wg CLI),
   marks peer ACTIVE, reports back.
7. Control plane generates the client configuration (server public key,
   endpoint, allowed IPs, DNS) and returns it.
8. Client imports config into WireGuard; handshake begins.
9. Agent reports handshake/traffic; control plane updates peer status.
10. Frontend polls connection status via REST/WebSocket.
```

**Disconnect / failover:**

```text
- User disconnects → peer removed or disabled via agent.
- Health monitor marks server DEGRADED/OFFLINE (thresholds from config).
- Next connect selects a replacement server; client must re-import the new
  config (no fake "seamless migration" in MVP — see §9).
```

## 7. Concurrency and Consistency

- Postgres is the system of record; Redis holds caches, short-lived sessions,
  rate-limit counters, and transient connection state.
- Peer address allocation: per-server allocation ranges are tracked in the DB;
  allocation happens in a short DB transaction with a unique constraint on
  (server_id, vpn_address) — retried on conflict (no Redis dependency for
  correctness).
- Distributed lock (Redis) used only for agent task processing and failover
  transitions where needed; every lock has a TTL and is reentrant-safe.
- All scheduled jobs (health checks, peer sync, agent task dispatch) are
  idempotent.

## 8. Observability

- Micrometer + Prometheus `/actuator/prometheus`: API latency, request count,
  error rate, DB latency, Redis health, agent health, peer count, connection
  failures, job durations.
- Structured JSON logging (Logback), correlation IDs; secrets never logged.
- Grafana dashboards: control plane, VPN servers, agents, users.
- Health endpoint `/actuator/health` with DB/Redis/agent liveness probes.

## 9. Failover — Honest Semantics

Three distinct things are separated in design and docs:

| Concept | MVP behavior |
|---|---|
| Server-side failover | Health monitor detects unhealthy server → marked DEGRADED/OFFLINE → Smart Connect selects another server on next connect attempt |
| Client reconnect | Client re-imports the new server's config and reconnects (manual or app-assisted retry) |
| True connection migration | NOT in MVP. WireGuard has no session migration primitive; a seamless migration requires client-side logic that the MVP does not fake |

The system will never present server-side state as "seamless migration".

## 10. Scaling Path (explicit, not implemented early)

```text
Single VM control plane + local Postgres/Redis
   → multiple VPN servers (additive, registry-driven)
   → multiple regions (additive)
   → multiple control-plane instances behind LB
   → managed Postgres, Redis cluster, distributed agents
```

Each step is a configuration/addition change, not a rewrite, because all
boundaries are interfaces. Docker Compose is the dev topology.

## 11. Free-Tier Strategy (summary)

- Dev: local Windows machine (Postgres/Redis/Prometheus/Grafana in Docker).
- First VPN region (US): Oracle Cloud Always Free VM (`VM.Standard.E2.1.Micro`
  AMD or `VM.Standard.A1.Flex` 2 OCPU/12 GB — limits halved June 2026),
  Ubuntu 24.04, WireGuard kernel module + agent.
- Provider abstraction (`CloudProvider` → `ManualServerProvider` first)
  so AWS/Azure/GCP/Oracle can be added without architectural change.
- Honest limits are documented in `docs/deployment/VPN_SERVER.md`:
  bandwidth caps, idle-reclamation risk, host-capacity issues, no HA, no SLA.

## 12. Key Architectural Decisions (index)

| ADR | Decision |
|---|---|
| ADR-001 | Monorepo layout: backend/ frontend/ vpn-agent/ infrastructure/ docs/ scripts/ |
| ADR-002 | Agent ↔ control plane: outbound HTTPS polling, per-agent token auth; no public WireGuard management surface |
| ADR-003 | vpn-agent implementation: Go + wgctrl-go (netlink); validated `wg` CLI as documented fallback |
| ADR-004 | Key management: keypair generated client-side; server stores public keys only |
| ADR-005 | Auth: JWT access (Bearer) + rotating refresh token in httpOnly cookie, Redis revocation |
| ADR-006 | Smart Connect: deterministic weighted scoring, configurable weights |
| ADR-007 | Free-tier first: OCI Always Free + ManualServerProvider |
| ADR-008 | Backend: single Maven module, hexagonal package structure |
| ADR-009 | Privacy features: DNS via configurable server-side resolver; no MITM; kill switch platform-gated |
