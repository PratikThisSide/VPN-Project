# OpenMesh VPN — Threat Model

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Status | Draft — pending approval |
| Method | STRIDE + trust boundaries |
| Related docs | HLD.md, LLD.md, DEPENDENCIES.md, RISK_REGISTER.md |

---

## 1. Assets

| Asset | Sensitivity | Where stored |
|---|---|---|
| User passwords | Critical | Argon2id hash only (Postgres) |
| Refresh tokens | Critical | Hash only (Postgres) |
| WireGuard public keys | Medium | Postgres (public by nature) |
| WireGuard private keys | Critical | Client devices ONLY — never on server |
| JWT signing secret | Critical | env var (server) |
| Agent tokens | Critical | Hashed in Postgres; plaintext on agent |
| Connection telemetry | Medium | Postgres (retention-limited, user-configurable) |
| Audit log | Medium | Postgres (append-only) |
| VPN server SSH/admin creds | Critical | Out of scope of control plane — never stored |

## 2. Trust Boundaries

```text
Internet ──► (B1) API gateway (TLS, rate limit) ──► Control plane
                 (B2) browser (SPA, TLS) ──────────► API
Internet ──► (B3) WireGuard UDP endpoint ──► VPN server (kernel)
Agent ──► (B4) HTTPS + bearer token ──► Control plane internal API
Control plane ──► (B5) Postgres / Redis (private network)
```

Threats are analyzed per boundary and per component below. The two most
important areas are **B4 (agent API)** and **WireGuard command execution**,
because a compromise there yields tunnel-level control.

## 3. STRIDE Analysis

### 3.1 Web/API layer

| Threat | Impact | Mitigation |
|---|---|---|
| Spoofing (fake user) | Account takeover | Argon2id, JWT signature, refresh rotation + reuse detection, device fingerprinting (basic) |
| Tampering (requests) | Data corruption | TLS everywhere, JWT signature, strict DTO validation (Bean Validation), versioned API |
| Repudiation | Abuse w/o trace | Audit log (async, append-only), correlation IDs |
| Info disclosure | Data leak | Minimal DTOs (no internal fields), RBAC on every endpoint, no private keys in any response |
| DoS | Availability | Redis rate limiting (per IP + principal), request size limits, actuator security, timeouts on all agent calls |
| Elevation | Admin actions | Method security + role checks; ADMIN only endpoints require `ADMIN`; `SERVER_OPERATOR` limited to server ops |

### 3.2 Command execution (WireGuard control)

| Threat | Impact | Mitigation (all enforced by tests) |
|---|---|---|
| Command injection via serverId/interface/peer/ip | Root RCE on VPN server | No shell; ProcessBuilder arg arrays; allowlists `^[a-zA-Z0-9_]{1,15}$` for interfaces; `WireGuardPublicKey` VO; IPs parsed via InetAddress then re-formatted; fixed command enum → path map |
| Agent token theft | Full peer control | High-entropy tokens, hashed at rest, IP allowlist on internal API, TLS, rotation, audit of agent auth failures |
| Task replay | Duplicate peers / inconsistency | Idempotent tasks, unique task IDs, dedupe in DB |
| Agent falsifying health | Wrong selection decisions | Cross-checks: heartbeat + handshake freshness vs client-reported; weights configurable; anomalies flagged (Phase 11) |

### 3.3 Data at rest / in transit

| Threat | Mitigation |
|---|---|
| DB exfiltration | Encryption at rest where provider supports (local: documented as dev-only); secrets never in DB except hashes; connection telemetry minimized (privacy by design) |
| TLS downgrade | HSTS, TLS 1.2+ only, secure cookies, CSP |
| Log leakage of secrets | Redacting pattern layout; tests assert no key/token/password in logs |

### 3.4 SSRF / network

| Threat | Mitigation |
|---|---|
| SSRF via server add/endpoint | `POST /api/v1/admin/servers` validates endpoint host as public IP or DNS name; no internal ranges allowed for initial agent polling (documented exception: private dev ranges behind env flag) |
| Public exposure of agent API | Internal path prefix `/internal/`, bearer token, firewall rules documented; never publicly routable |

### 3.5 Privacy threats

| Threat | Mitigation |
|---|---|
| Browsing history collection | Not collected by design; telemetry = durations/bytes/server only; per-user telemetry toggle; retention policy |
| DNS leaks on client | Config delivers VPN DNS; DNS leak detection in diagnostics; IPv6 handling documented |
| Ad-block MITM temptation | DNS-level blocking only (ADR-009); no TLS interception possible |

## 4. Injection Test Matrix (must be part of test suite)

For each API field that flows toward WireGuard ops, tests assert that payloads
like the following are rejected or handled inertly:

```text
; rm -rf /            |admin"; wg-quick down wg0|
$(whoami)             |`id`                      |&whoami
--interface wg0;id    |1;wg set wg0 peer ...     |../../etc/passwd
```

Additionally, unit tests on the command executor prove that arguments are
passed as array elements (never concatenated), that unknown commands are
refused, and that timeouts kill runaway processes.

## 5. Dependency / Supply-Chain Risks

- Dependencies pinned (Maven lock via enforcer + versions), SBOM generated
  (CycloneDX plugin) in CI.
- Every dependency is Apache-2.0/MIT-compatible (see DEPENDENCIES.md).
- No JitPack/untrusted repos; Maven Central only (exception: none in MVP).

## 6. Residual Risks (accepted, documented)

| # | Risk | Why accepted | Where documented |
|---|---|---|---|
| R1 | Agent API bearer-token only (no mTLS yet) | mTLS adds PKI ops burden; IP allowlist + TLS + rotation mitigate | ADR-002 |
| R2 | Free-tier VM reclamation / capacity | External, uncontrollable; documented, health monitoring surfaces it | VPN_SERVER.md |
| R3 | No seamless migration on failover | WireGuard limitation; honest UX instead | HLD §9 |
| R4 | Windows client kill switch not in MVP | Requires signed driver/service; out of scope until evaluated per-platform | ADR-009 |

## 7. Security Review Process

- Every phase ends with a security review section (per phase report).
- `git secrets`-style pre-commit hook scanning for key material (scripts/).
- `.env.example` is the only committed env file.
