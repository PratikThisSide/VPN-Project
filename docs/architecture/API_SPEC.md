# OpenMesh VPN — API Specification (v1)

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Base path | `/api/v1` |
| Serialization | JSON (RFC 8259) |
| Errors | RFC 9457 `application/problem+json` |
| Auth | `Authorization: Bearer <access-jwt>`; refresh via httpOnly cookie |
| Docs | OpenAPI 3.1 served at `/swagger-ui.html` (dev), generated from annotations |

Every endpoint below has a use case; none are speculative. Internal agent
endpoints are prefixed `/internal/agent/v1` and are not part of the public
contract.

---

## 1. Authentication (`/auth`)

### 1.1 Register
```
POST /auth/register
{ "email": "...", "password": "...", "displayName": "..." }
→ 201 { "userId", "email", "displayName", "emailVerified": false }
```
Use case: create account. Rate limited 5/min/IP.

### 1.2 Login
```
POST /auth/login
{ "email": "...", "password": "..." }
→ 200 { "accessToken", "expiresIn", "user": {...} }
Set-Cookie: refresh_token=<opaque>; HttpOnly; Secure; SameSite=Strict; Path=/api/v1/auth
```
Use case: obtain session. On success: audit event; on failure: audit + lockout
after 10 failures (15 min).

### 1.3 Refresh
```
POST /auth/refresh
Cookie: refresh_token=...
→ 200 { "accessToken", "expiresIn" }
```
Rotation: old token revoked, new token issued; reuse detection revokes family.

### 1.4 Logout
```
POST /auth/logout          (auth)
→ 204
```
Revokes refresh token + denylists access token remainder in Redis.

### 1.5 Request password reset / Reset
```
POST /auth/password/reset-request { "email": "..." }   → 202 always
POST /auth/password/reset { "token": "...", "newPassword": "..." } → 204
```
Use case: account recovery; response is constant-time to avoid enumeration.

### 1.6 Verify email
```
POST /auth/email/verify { "token": "..." } → 204
```
Architecture in place in MVP; actual email sending needs an SMTP provider —
documented gap (see IMPLEMENTATION_PLAN Phase 2).

### 1.7 Delete account
```
DELETE /auth/account            (auth)
{ "password": "..." }
→ 204
```
Cascades devices, peers, tokens, telemetry per retention policy.

## 2. Users (`/users`)

```
GET  /users/me                (auth) → profile + settings
PATCH /users/me               (auth) { "displayName"?, "privacyTelemetryEnabled"? }
GET  /users/me/settings       (auth) → preferences (country, privacy features)
PUT  /users/me/settings       (auth) { "preferredCountryCode"?, "adBlocking"?, "customDns"? }
```
Use cases: profile view/update, privacy preference management.

## 3. Devices (`/devices`)

```
GET    /devices                       (auth) → list with status + last handshake
POST   /devices                       (auth) { "name", "platform", "wireguardPublicKey" }
       → 201 device; validates key format; refuses duplicate keys
PATCH  /devices/{id}                  (auth) { "name"? }
DELETE /devices/{id}                  (auth) → removes device + disables/removes peer via agent task
POST   /devices/{id}/keypair          (auth) → client-side keypair guidance is frontend-only; no private key endpoint exists
```
Use case: device lifecycle. WireGuard keypairs are generated client-side
(ADR-004); the API accepts only public keys.

## 4. VPN (`/vpn`)

```
GET  /vpn/servers             (auth) → ONLINE servers: id, name, country, city,
                                       current health score, load, latency, bandwidth hint
POST /vpn/connect             (auth) { "deviceId", "countryCode"? , "preferLowLatency"? }
      → 201 { "server": {...}, "config": "<wireguard config text>",
              "peerStatus": "ACTIVE", "vpnAddress": "10.100.0.5/32",
              "dns": ["10.100.0.1"] }
POST /vpn/disconnect          (auth) { "deviceId" } → 204 (peer disabled via agent)
GET  /vpn/status              (auth) → current connection snapshot per device:
       handshake age, rx/tx bytes, server, uptime
POST /vpn/diagnostics         (auth) { "deviceId" } → structured diagnostics (LLD §9)
GET  /vpn/config/{deviceId}   (auth) → regenerate/download config text
```
Use cases: server browsing, Smart Connect, disconnect, live status,
diagnostics, config re-download.

## 5. Analytics (`/analytics`)

```
GET /analytics/usage            (auth) ?from&to&granularity
      → per-day: activeSeconds, bytesUp, bytesDown, serversUsed, avgLatencyMs, failures
GET /analytics/connections      (auth) ?from&to → connection history (paged)
```
Use case: user-facing usage dashboard. Privacy: when telemetry disabled,
returns aggregates with no server breakdown and no timestamps finer than day.

## 6. Admin (`/admin`, role ADMIN)

```
GET    /admin/users                    ?page → list
PATCH  /admin/users/{id}               { "status"? , "roles"? }
GET    /admin/servers                  → all servers with health
POST   /admin/servers                  { name, countryCode, region, city, provider,
                                        publicIp, endpoint, wireguardPublicKey,
                                        interfaceName, subnetCidr, capacityMaxPeers }
POST   /admin/servers/{id}/register-agent   → returns agent token ONCE (display + hash stored)
PATCH  /admin/servers/{id}/status      { "status" }   // MAINTENANCE|DRAINING|ONLINE...
GET    /admin/servers/{id}/metrics     ?from&to
GET    /admin/audit-log                ?action&actor&from&to (paged)
GET    /admin/dashboard/summary        → active users/devices, online servers,
                                        connections now, error counters, load
```
Use cases: fleet operations, agent onboarding, status control, audit review.

## 7. Notifications

```
GET  /notifications          (auth) → recent (paged)
POST /notifications/read     (auth) { "id"? } → mark read
```

## 8. Internal agent API (`/internal/agent/v1`)

Bearer agent-token; IP allowlist; not documented in OpenAPI public spec.

```
GET    /tasks?serverId={id}&since=<cursor>       → [ {taskId, type, payload} ]
POST   /tasks/{id}/result                        { "status", "result"? , "error"? }
POST   /heartbeat                                { "status", "loadPct", "version", "uptimeS" }
POST   /metrics                                  [ {metric batch} ]
POST   /diagnostics/{taskId}/result              structured diagnostic result
```

## 9. Response envelope & errors

- Success: plain resource representations (no wrapping envelope).
- Error: `application/problem+json` with `traceId` (correlated to logs).
- Pagination: `?page=&size=` → `Link` header + `X-Total-Count`.

## 10. Security notes

- CORS: allowlist of origins (dev: localhost:5173; prod: configured).
- All endpoints: TLS in prod; HSTS; CSP; no `Access-Control-Allow-Origin: *`.
- WebSocket (`/ws/admin`, `/ws/status`): token auth at handshake (Subprotocol
  `auth` or query param — never cookie-only), Origin validated.
