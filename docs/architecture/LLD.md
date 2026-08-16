# OpenMesh VPN — Low-Level Design (LLD)

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Status | Draft — pending approval |
| Related docs | HLD.md, DATABASE_SCHEMA.md, API_SPEC.md, THREAT_MODEL.md |

---

## 1. Backend Structure (single Maven module)

```text
backend/
├── pom.xml
├── src/main/java/com/openmesh/vpn/
│   ├── OpenMeshApplication.java
│   ├── api/                     # controllers, dto (records), exception handlers
│   │   ├── auth/  users/  devices/  vpn/  servers/
│   │   ├── diagnostics/  analytics/  admin/  privacy/  audit/
│   │   └── common/              # ApiError, ProblemDetail mapping, GlobalExceptionHandler
│   ├── application/             # use cases / services, ports (interfaces)
│   │   ├── auth/  users/  devices/  vpn/  selection/  health/  agent/
│   │   ├── diagnostics/  analytics/  privacy/  audit/  notifications/
│   │   └── ports/               # e.g. WireGuardPort, AgentClientPort, MetricsPort, IdGenerator
│   ├── domain/                  # entities, value objects, domain services, exceptions
│   │   ├── user/  device/  vpn/  server/  selection/  analytics/  audit/
│   │   └── vo/                  # WireGuardPublicKey, IpAddress, VpnAddress, ServerScore, etc.
│   └── infrastructure/
│       ├── persistence/         # JPA entities, repositories, Flyway migrations (db/migration)
│       ├── redis/               # cache, rate limiter, locks, session store
│       ├── security/            # JwtService, filters, password encoder, RBAC
│       ├── wireguard/           # command executor, wg CLI adapter (fallback), config renderer
│       ├── agent/               # AgentClient (HTTPS polling, task queue)
│       ├── cloud/               # CloudProvider interface + ManualServerProvider
│       ├── metrics/             # Micrometer config, health probes
│       └── config/              # property binding, beans
└── src/test/                    # unit + integration (Testcontainers)
```

Rationale: hexagonal layout inside one Maven module. Multi-module Maven was
rejected (see ADR-008) — it adds build complexity with no benefit at this
scale while still giving full layer isolation via `ports`/`adapters` and
ArchUnit enforcement.

## 2. Key Domain Objects

### 2.1 Value objects (immutable, validated at construction)

| VO | Validation |
|---|---|
| `WireGuardPublicKey` | exactly 44 chars, base64url, decodes to 32 bytes |
| `WireGuardPrivateKey` | same rules; NEVER persisted or logged |
| `IpAddress` | valid IPv4/IPv6 |
| `VpnAddress` | IP + prefix within a server subnet |
| `ServerEndpoint` | host:port, host is DNS name or IP (validated) |
| `HealthScore` / `ServerScore` | 0–100 int + breakdown |
| `UserId`, `DeviceId`, `ServerId`, `PeerId` | UUID |

### 2.2 Domain services (business logic lives here)

| Service | Responsibility |
|---|---|
| `PasswordPolicy` | Argon2id hashing, breach-vector-free policy |
| `AuthService` | login/register/refresh/logout, token rotation, revocation |
| `DeviceService` | device CRUD, platform validation, status |
| `PeerLifecycle` | peer create/disable/delete + address allocation |
| `WireGuardConfigRenderer` | deterministic config generation (never logs private keys) |
| `ServerSelectionService` | Smart Connect scoring (ADR-006) |
| `HealthAggregator` | server health score from agent reports + weights config |
| `FailoverService` | state transitions, replacement selection |
| `DiagnosticsEngine` | structured diagnostics orchestration |
| `AnalyticsService` | usage aggregation (privacy-preserving) |
| `AuditService` | audit event capture (async, outbox-style) |

## 3. Ports (interfaces at infrastructure boundaries)

```java
public interface WireGuardPort {          // implemented by agent-backed adapter
    PeerInfo createPeer(PeerSpec spec);
    void removePeer(RemovePeerSpec spec);
    void disablePeer(DisablePeerSpec spec);       // keep keys, remove from wg
    PeerStatus getPeerStatus(PeerQuery query);
    List<PeerStatus> listPeers(ServerRef server);
    ServerRuntimeInfo getServerRuntime(ServerRef server); // iface, listen port, etc.
}

public interface AgentClientPort {
    void enqueueTask(AgentTask task);              // idempotent
    TaskResult awaitResult(AgentTaskId id, Duration timeout);
    Optional<AgentHeartbeat> lastHeartbeat(ServerRef server);
}

public interface ServerRegistryPort {             // read model for selection
    List<ServerSnapshot> onlineServersIn(Country country);
    ServerSnapshot byId(ServerId id);
}

public interface MetricsPort {                    // Prometheus/Micrometer facade
    void recordLatency(String endpoint, Duration d);
    void incrementCounter(String name, String... tags);
    void recordServerHealth(ServerId id, HealthScore score);
}

public interface TimeSource { LocalDateTime now(); }  // testability
```

The `WireGuardPort` implementation is thin: it validates the spec, builds a
validated task DTO, and pushes it to the agent via `AgentClientPort`. The
agent owns the actual WireGuard mutation (ADR-003). This keeps "no shell
execution in the control plane" literally true.

## 4. Command-Execution Security (control plane and agent)

Rules (enforced by tests, see THREAT_MODEL §4):

1. **Never** build commands from user input; never use `Runtime.exec(String)`
   or `bash -c`.
2. All command args go through `ProcessBuilder` argument arrays (no shell
   interpretation) or through wgctrl-go netlink calls (agent).
3. Allowlists:
   - interface names: `^[a-zA-Z0-9_]{1,15}$`
   - public keys: `WireGuardPublicKey` VO validation
   - IPs/CIDRs: parsed and re-formatted by `InetAddress`/custom parser
   - command names: fixed enum → path mapping (`/usr/bin/wg`, `/usr/bin/wg-quick`)
4. Timeouts: default 10s (configurable); SIGTERM then kill on expiry.
5. Exit code + stderr captured and mapped to structured exceptions.
6. Logs redact keys/tokens (dedicated `RedactingPatternLayout`).
7. Agent applies the same rules when executing tasks.

## 5. Agent Design (vpn-agent)

Go service (single static binary) — see ADR-002/003.

```text
vpn-agent/
├── cmd/agent/main.go
├── internal/
│   ├── config/        # env-based config (token, control plane URL, iface name)
│   ├── wireguard/     # wgctrl-go adapter: peer add/remove/status, traffic
│   ├── metrics/       # gopsutil: CPU, RAM, disk, network counters
│   ├── health/        # ping/dns/latency probes (for diagnostics)
│   ├── client/        # HTTPS client to control plane (retries, backoff, jitter)
│   ├── tasks/         # task poller + executor + result reporting
│   └── state/         # local state cache (peers, last sync)
```

### 5.1 Control-plane protocol (agent is always the HTTPS client)

```text
GET  /internal/agent/v1/tasks?serverId=..&since=<cursor>   → [Task]
POST /internal/agent/v1/tasks/{id}/result                 → ack
POST /internal/agent/v1/heartbeat                         → {status, load, version}
POST /internal/agent/v1/metrics                           → metric batch
```

- Auth: `Authorization: Bearer <agent-token>`; token is a high-entropy
  secret generated at registration, stored hashed in the control plane DB,
  rotatable. Endpoint is additionally firewalled to agent IPs (defense in
  depth). mTLS is a documented future hardening (ADR-002).
- Poll interval: 5s default, with ±20% jitter; exponential backoff on error.
- Tasks are idempotent: `createPeer`, `removePeer`, `disablePeer`,
  `reloadConfig`, `runDiagnostics`, `applyDnsBlocklist`.

### 5.2 Agent → WireGuard

Primary: `wgctrl-go` (netlink, no shell). Fallback (documented): strict
ProcessBuilder wrapper around `wg` with allowlist validation. Either way the
agent never accepts free-form commands.

## 6. Health & Metrics Pipeline

```text
agent (gopsutil + wgctrl stats)  → POST /internal/agent/v1/metrics (5s)
   → control plane validates, upserts server_metrics (rolling window)
   → HealthAggregator computes health score every 15s
   → server_health / peer health cache in Redis (TTL 30s)
   → Prometheus scrape of control plane exposes: openmesh_server_health{server,score},
     openmesh_peer_rx_bytes_total, openmesh_peer_tx_bytes_total, ...
   → thresholds breach → server status transition + audit event + notification
```

Health weights (configurable via `application.yml`):

```yaml
openmesh:
  health:
    weights:            # default from design doc
      latency: 35
      packetLoss: 20
      jitter: 15
      serverLoad: 15
      bandwidth: 15
    latency-ideal-ms: 50
    latency-max-ms: 500
    packet-loss-max: 5.0
    jitter-max-ms: 60
    load-max: 90
```

Scoring is a pure function `(metrics, weights) → HealthScore` — unit tested.

## 7. Smart Connect (Server Selection)

`ServerSelectionService.select(criteria, candidates)`:

1. Filter: status ONLINE, country preference (optional), capacity headroom.
2. Score each candidate: `score = Σ wᵢ · subscoreᵢ` where each subscore is
   normalized 0–100; missing data → neutral 50; data freshness decay
   (stale > 5 min counts as 0 for that metric).
3. Tie-breaker: server id (lexicographic) → deterministic across instances.
4. Return ordered list (primary + fallbacks).

Deterministic and pure → unit-testable with fixture metrics (see
IMPLEMENTATION_PLAN Phase 8 acceptance).

## 8. Failover States

```text
PROVISIONING → ONLINE ⇄ DEGRADED ⇄ OFFLINE
                  ↕            ↕
              MAINTENANCE   DRAINING
```

- Degraded threshold / OFFLINE threshold configurable.
- `FailoverService` runs on a schedule: transitions + audit + notification.
- Peers on a DRAINING/OFFLINE server are marked `NEEDS_RECONNECT`; clients
  see "reconnect recommended" — no silent migration (HLD §9).

## 9. Diagnostics Engine

`POST /api/v1/vpn/diagnostics` (needs active connection) returns:

```json
{
  "internet": "PASS", "vpnServer": "PASS", "wireguardHandshake": "PASS",
  "dns": "PASS", "ipv6": "SKIP",
  "packetLoss": 0.2, "latencyMs": 142, "jitterMs": 8,
  "overall": "GOOD", "ranAt": "2026-08-16T12:00:00Z"
}
```

Server-side probes are executed by the agent (`runDiagnostics` task);
client-side probes are executed in the frontend (fetch timing, WebRTC-style
connectivity checks are out of MVP scope — documented). Results are stored
(connection_events) with retention.

## 10. Frontend Structure

```text
frontend/
├── src/
│   ├── api/            # typed API client (fetch wrapper, auth interceptor)
│   ├── auth/           # token store, refresh handling
│   ├── components/     # ui primitives (Button, Card, Badge, Spinner, Modal)
│   ├── features/       # dashboard, servers, devices, connect, diagnostics,
│   │                   # privacy, usage, settings, admin
│   ├── hooks/          # useAuth, useWebSocket, useServerHealth, useUsage
│   ├── pages/          # route pages
│   └── lib/            # wg config parser, QR generation (qrcode lib)
└── vite.config.ts      # dev proxy → backend, CSP-friendly build
```

- React Router; state via TanStack Query (server state) + minimal context.
- WebSocket used only for: admin real-time board, connection status push
  (feature-gated, HLD §9 use-case).
- QR code for mobile config import: `qrcode` package renders the config text.

## 11. Authentication / Authorization

| Item | Design |
|---|---|
| Access token | JWT, HS256 (secret ≥ 256-bit, from env), 15 min TTL, claims: `sub, role, dev` |
| Refresh token | opaque 256-bit random, stored hashed in Postgres, httpOnly+Secure cookie, 30 days, rotation + reuse detection (revoke family on reuse) |
| Logout | revoke refresh token + Redis denylist for access token remainder |
| Password hashing | Argon2id (bcrypt acceptable fallback) via Spring Security |
| RBAC | USER / ADMIN / SERVER_OPERATOR; method-security annotations; hierarchical checks for admin ops |
| Rate limiting | Redis sliding-window per IP+principal: auth 5/min, API 120/min default (configurable) |
| Session data | Redis for transient state only |

See ADR-005 for rationale.

## 12. Configuration

All secrets via environment variables (`.env.example` with placeholders, never
committed). Namespace `openmesh.*` for custom props. Profile-based:
`dev` (Docker Compose infra, relaxed CORS), `prod` (strict).

## 13. Error Model

`ProblemDetail` (RFC 9457) responses: `type, title, status, detail, instance,
traceId, errors[]`. Domain exceptions map to codes:
`AUTH_INVALID_CREDENTIALS, DEVICE_NOT_FOUND, PEER_CONFLICT, SERVER_UNAVAILABLE,
SELECTION_NO_CANDIDATES, RATE_LIMITED, ...`.

## 14. Testing Strategy

| Layer | Tool | Coverage focus |
|---|---|---|
| Unit | JUnit 5 + AssertJ | VOs, scoring, config renderer, token logic, domain services |
| Integration | SpringBootTest + Testcontainers (Postgres, Redis) | repos, auth flows, peer lifecycle |
| API | MockMvc + MockWebServer | controllers, security, validation, rate limits |
| Security | custom tests | injection attempts (see THREAT_MODEL), RBAC matrix, token reuse |
| Arch | ArchUnit | dependency rules (api→application→domain, infra isolation) |
| Frontend | Vitest + Testing Library | components, hooks, critical flows |
| E2E (later) | Playwright | signup → connect → diagnostics (requires real server) |

## 15. Naming / Conventions

- Commits: `feat(auth): …` / `fix(vpn): …` / `test(selection): …` / `docs(architecture): …`
- Java: records for DTOs/VOs, constructor injection, `final` locals, no
  magic numbers (constants in config-bound classes).
- SQL: Flyway `V{n}__description.sql`, snake_case.
