# OpenMesh VPN — Dependency & Licensing Analysis

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Project license | Apache-2.0 |
| Policy | Dependencies must be OSI-approved licenses compatible with Apache-2.0; Maven Central only; versions pinned; SBOM generated in CI (CycloneDX) |

---

## 1. Backend (Java 21, Spring Boot 3.5.x)

| Dependency | Version (pin at Phase 1) | License | Purpose / Notes |
|---|---|---|---|
| Spring Boot 3.5.x (spring-boot-starter-*) | 3.5.16 (latest 3.x patch) | Apache-2.0 | Web, Security, Data JPA, Validation, Actuator, WebSocket, Data Redis |
| spring-boot-starter-web | — | Apache-2.0 | REST API |
| spring-boot-starter-security | — | Apache-2.0 | AuthN/Z |
| spring-boot-starter-data-jpa + PostgreSQL driver | org.postgresql:postgresql 42.7.x | BSD-2 | JPA + Postgres 17 |
| Flyway (flyway-core, flyway-database-postgresql) | 11.x | Apache-2.0 | Migrations |
| spring-boot-starter-data-redis | — | Apache-2.0 | Cache, rate limit, locks, session state |
| jjwt (io.jsonwebtoken) 0.12.x | 0.12.6+ | Apache-2.0 | JWT access tokens |
| spring-security-crypto | — | Apache-2.0 | Argon2id/BCrypt |
| bucket4j-core | 8.x | Apache-2.0 | Rate limiting (Redis-backed) |
| springdoc-openapi-starter-webmvc-ui | 2.8.x | Apache-2.0 | OpenAPI 3.1 + Swagger UI (dev profile) |
| Micrometer registry prometheus | — | Apache-2.0 | Metrics |
| Lombok | 1.18.x | MIT | Optional; records preferred — use sparingly or omit |
| MapStruct | — (avoid unless needed) | Apache-2.0 | DTO mapping (records reduce need) |

### Test scope

| Dependency | License |
|---|---|
| JUnit 5, AssertJ, Mockito | EPL-2.0 / Apache-2.0 / MIT |
| Testcontainers (postgresql, redis) | MIT |
| spring-boot-starter-test | Apache-2.0 |
| ArchUnit | Apache-2.0 |
| MockWebServer (okhttp3) | Apache-2.0 |
| JaCoCo | EPL-2.0 |

## 2. vpn-agent (Go)

| Dependency | License | Notes |
|---|---|---|
| golang.zx2c4.com/wireguard/wgctrl | MIT | Netlink control of WireGuard |
| gopsutil (shirou/gopsutil) | BSD-3 | CPU/RAM/disk/network metrics |
| Standard library HTTP/JSON | BSD-3 | Agent control-plane client |

Go 1.22+ toolchain required to build. Agent is distributed as a static binary.

## 3. Frontend (React + TypeScript)

| Dependency | License | Notes |
|---|---|---|
| React 19 + react-dom | MIT | |
| TypeScript 5.x | Apache-2.0 | |
| Vite 6/7 | MIT | Build |
| TanStack Query | MIT | Server state |
| react-router-dom | MIT | Routing |
| zod | MIT | Runtime validation of API payloads |
| qrcode | MIT | Config QR for mobile |
| Vitest + Testing Library | MIT | Tests |
| ESLint + Prettier | MIT (ESLint), MIT (Prettier) | Lint/format |

## 4. Infrastructure (Docker images)

| Image | License (project) | Notes |
|---|---|---|
| postgres:17-alpine | PostgreSQL License | Dev DB |
| redis:7-alpine | BSD-3 | Dev cache |
| prom/prometheus | Apache-2.0 | Metrics |
| grafana/grafana | AGPL-3.0 | **AGPL — self-hosted use is fine; note for redistribution** |
| nginx:alpine | BSD-2 | Dev reverse proxy |

**AGPL note:** Grafana is used only as a self-hosted dashboard in
infrastructure; it is not linked into distributed code, so it does not affect
the project's Apache-2.0 license, but any *derived* Grafana dashboard JSON is
fine to ship. No proprietary Grafana features are required.

## 5. WireGuard (protocol/tools)

| Component | License | Notes |
|---|---|---|
| WireGuard kernel module / wireguard-tools (wg, wg-quick) | GPL-2.0 | Runs as system service on VPN servers; not linked into our binaries; no copyleft contamination of the Java/Go/React code |
| Official WireGuard clients (Windows/macOS/Android) | GPL-2.0 | Used by end users; not distributed by us in MVP |

## 6. Provenance / supply-chain measures

- All Maven deps from Maven Central only (repositories locked in pom.xml).
- `mvn dependency:tree` review before each new dependency; dependency-check
  (OWASP) in CI (later phase).
- CycloneDX SBOM generated per release.
- Frontend: package-lock.json committed; `npm audit` in CI.
- Go: `go.sum` committed.

## 7. Decision log

- No JitPack/GitHub-repo dependencies in the backend (wg-easy-wrapper rejected:
  wraps third-party service, adds supply-chain surface).
- No commercial SDKs. No cloud-provider SDKs in MVP (ManualServerProvider).
- Java flight-recorder-friendly: no native agents.
