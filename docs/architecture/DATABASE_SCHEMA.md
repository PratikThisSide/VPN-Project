# OpenMesh VPN — Database Schema Design

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Status | Draft — pending approval |
| Migration tool | Flyway (PostgreSQL 17) |
| Naming | snake_case; UUID PKs (`gen_random_uuid()`); `created_at`/`updated_at` on mutable tables |

---

## 1. Conventions

- All timestamps `timestamptz`.
- Byte counters `bigint` (bytes), durations `integer` (ms) unless noted.
- Soft delete only where documented (devices, peers) — audit needs it.
- Indexes below are derived from query patterns (join + filter paths),
  not speculative.
- Unique constraints are the concurrency guard for peer address allocation.

## 2. Tables

### 2.1 users

```sql
CREATE TABLE users (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email         varchar(320) NOT NULL,
  password_hash varchar(255) NOT NULL,          -- Argon2id
  display_name  varchar(100) NOT NULL,
  email_verified_at timestamptz,
  status        varchar(20) NOT NULL DEFAULT 'ACTIVE',  -- ACTIVE|DISABLED|DELETED
  last_login_at timestamptz,
  privacy_telemetry_enabled boolean NOT NULL DEFAULT true,
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_users_email ON users (lower(email));
```

### 2.2 roles + user_roles

```sql
CREATE TABLE roles (
  id   varchar(30) PRIMARY KEY,     -- USER | ADMIN | SERVER_OPERATOR
  description text
);
CREATE TABLE user_roles (
  user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role_id varchar(30) NOT NULL REFERENCES roles(id),
  PRIMARY KEY (user_id, role_id)
);
```

### 2.3 devices

```sql
CREATE TABLE devices (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  name        varchar(100) NOT NULL,
  platform    varchar(30) NOT NULL,            -- WINDOWS|MACOS|LINUX|ANDROID|IOS|ROUTER|OTHER
  public_key  varchar(44) NOT NULL,            -- WireGuard public key (client-generated)
  vpn_address inet,                            -- assigned on first connect
  server_id   uuid REFERENCES vpn_servers(id) ON DELETE SET NULL,
  status      varchar(20) NOT NULL DEFAULT 'REGISTERED',  -- REGISTERED|ACTIVE|DISABLED
  last_handshake_at timestamptz,
  last_seen_at      timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_devices_user ON devices (user_id);
CREATE UNIQUE INDEX uq_devices_public_key ON devices (public_key);
CREATE INDEX idx_devices_server ON devices (server_id);
```

**Note:** `vpn_address` lives on the device (1 device = 1 peer). No private
key column exists, by design (ADR-004).

### 2.4 vpn_servers

```sql
CREATE TABLE vpn_servers (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name            varchar(100) NOT NULL,
  country_code    varchar(2)  NOT NULL,          -- ISO 3166-1 alpha-2: 'US'
  region          varchar(100) NOT NULL,         -- e.g. 'US-East'
  city            varchar(100),
  provider        varchar(50) NOT NULL,          -- MANUAL|ORACLE|AWS|...
  public_ip       inet NOT NULL,
  endpoint        varchar(255) NOT NULL,         -- host:port, validated
  wireguard_public_key varchar(44) NOT NULL,
  interface_name  varchar(15) NOT NULL DEFAULT 'wg0',
  subnet_cidr     cidr NOT NULL,                 -- peer address range, e.g. 10.100.0.0/24
  dns_servers     text[] NOT NULL DEFAULT '{10.100.0.1}',
  status          varchar(20) NOT NULL DEFAULT 'PROVISIONING',
                  -- PROVISIONING|ONLINE|DEGRADED|OFFLINE|MAINTENANCE|DRAINING
  capacity_max_peers int NOT NULL DEFAULT 250,
  agent_token_hash   varchar(255),               -- set at registration; rotate supported
  agent_last_seen_at timestamptz,
  agent_version      varchar(30),
  current_health_score smallint,                 -- 0..100, updated by HealthAggregator
  last_health_check_at timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_servers_endpoint ON vpn_servers (endpoint);
CREATE INDEX idx_servers_status_country ON vpn_servers (status, country_code);
```

### 2.5 vpn_peers (server-side view of the device peer)

```sql
CREATE TABLE vpn_peers (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  server_id     uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
  device_id     uuid NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
  public_key    varchar(44) NOT NULL,
  vpn_address   inet NOT NULL,
  status        varchar(20) NOT NULL DEFAULT 'PENDING',  -- PENDING|ACTIVE|DISABLED|REMOVED
  last_handshake_at timestamptz,
  rx_bytes bigint NOT NULL DEFAULT 0,
  tx_bytes bigint NOT NULL DEFAULT 0,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_peers_server_address ON vpn_peers (server_id, vpn_address);
CREATE UNIQUE INDEX uq_peers_server_key ON vpn_peers (server_id, public_key);
CREATE INDEX idx_peers_device ON vpn_peers (device_id);
CREATE INDEX idx_peers_server_status ON vpn_peers (server_id, status);
```

The `(server_id, vpn_address)` unique index is the allocation guard:
insert-transaction-retry pattern, no Redis needed for correctness.

### 2.6 vpn_routes

```sql
CREATE TABLE vpn_routes (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  server_id  uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
  cidr       cidr NOT NULL,
  type       varchar(20) NOT NULL DEFAULT 'FULL',   -- FULL|SPLIT_SUBNET|DOMAIN (Phase 10)
  priority   int NOT NULL DEFAULT 100,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX uq_routes_server_cidr ON vpn_routes (server_id, cidr);
```

### 2.7 connections + connection_events

```sql
CREATE TABLE connections (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id       uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  device_id     uuid NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
  server_id     uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE SET NULL,
  connected_at  timestamptz NOT NULL,
  disconnected_at timestamptz,
  bytes_up      bigint NOT NULL DEFAULT 0,
  bytes_down    bigint NOT NULL DEFAULT 0,
  status        varchar(20) NOT NULL,              -- ACTIVE|CLOSED|FAILED|FAILED_OVER
  failure_reason varchar(255),
  client_ip     inet,                              -- pre-VPN egress IP (privacy: configurable)
  created_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_connections_user_time ON connections (user_id, connected_at DESC);
CREATE INDEX idx_connections_server ON connections (server_id, connected_at DESC);

CREATE TABLE connection_events (
  id            bigserial PRIMARY KEY,
  connection_id uuid NOT NULL REFERENCES connections(id) ON DELETE CASCADE,
  type          varchar(40) NOT NULL,   -- CONNECT|DISCONNECT|HANDSHAKE|FAILOVER|RECONNECT|DIAGNOSTIC
  payload       jsonb NOT NULL DEFAULT '{}',   -- structured, no free text URLs
  occurred_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_conn_events_conn ON connection_events (connection_id, occurred_at);
```

### 2.8 server_metrics (rolling window)

```sql
CREATE TABLE server_metrics (
  id            bigserial PRIMARY KEY,
  server_id     uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
  collected_at  timestamptz NOT NULL,
  cpu_pct       double precision,
  ram_pct       double precision,
  disk_pct      double precision,
  net_rx_bps    bigint,
  net_tx_bps    bigint,
  latency_ms    double precision,
  packet_loss_pct double precision,
  jitter_ms     double precision,
  active_peers  int,
  rx_bytes_total bigint,
  tx_bytes_total bigint
);
CREATE INDEX idx_server_metrics_time ON server_metrics (server_id, collected_at DESC);
-- retention: partitioned by month (Phase 7) or pruning job (MVP)
```

### 2.9 user_settings

```sql
CREATE TABLE user_settings (
  user_id         uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  preferred_country_code varchar(2),          -- NULL = auto
  preferred_protocol varchar(20) DEFAULT 'WIREGUARD',
  privacy_features jsonb NOT NULL DEFAULT '{}',  -- {"adBlocking":false,"telemetry":true,"customDns":null}
  updated_at timestamptz NOT NULL DEFAULT now()
);
```

### 2.10 dns_rules

```sql
CREATE TABLE dns_rules (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid REFERENCES users(id) ON DELETE CASCADE,  -- NULL = global/admin rule
  domain     varchar(255) NOT NULL,
  action     varchar(10) NOT NULL,            -- BLOCK|ALLOW|CUSTOM_IP
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_dns_rules_user ON dns_rules (user_id);
```

### 2.11 audit_logs

```sql
CREATE TABLE audit_logs (
  id            bigserial PRIMARY KEY,
  actor_id      uuid,                          -- NULL for system/agent actions
  actor_role    varchar(30),
  action        varchar(100) NOT NULL,         -- e.g. PEER_CREATE, SERVER_STATUS_CHANGE
  resource_type varchar(50),
  resource_id   uuid,
  ip_address    inet,
  user_agent    varchar(255),
  outcome       varchar(10) NOT NULL,          -- SUCCESS|FAILURE
  metadata      jsonb NOT NULL DEFAULT '{}',
  occurred_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_actor_time ON audit_logs (actor_id, occurred_at DESC);
CREATE INDEX idx_audit_action_time ON audit_logs (action, occurred_at DESC);
-- append-only: UPDATE/DELETE denied by DB role (documented in migration comments)
```

### 2.12 notifications

```sql
CREATE TABLE notifications (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  type       varchar(40) NOT NULL,   -- SERVER_DEGRADED|RECONNECT_REQUIRED|ACCOUNT
  title      varchar(200) NOT NULL,
  body       varchar(500),
  read_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_user_read ON notifications (user_id, read_at);
```

### 2.13 refresh_tokens

```sql
CREATE TABLE refresh_tokens (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id      uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash   varchar(64) NOT NULL,           -- SHA-256 of opaque token
  family_id    uuid NOT NULL,                  -- rotation family
  expires_at   timestamptz NOT NULL,
  revoked_at   timestamptz,
  replaced_by  uuid,
  ip_address   inet,
  user_agent   varchar(255),
  created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_family ON refresh_tokens (family_id);
CREATE UNIQUE INDEX uq_refresh_hash ON refresh_tokens (token_hash);
```

### 2.14 agent_tasks

```sql
CREATE TABLE agent_tasks (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  server_id   uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
  type        varchar(40) NOT NULL,     -- CREATE_PEER|REMOVE_PEER|DISABLE_PEER|DIAGNOSTICS|...
  payload     jsonb NOT NULL,
  status      varchar(20) NOT NULL DEFAULT 'QUEUED',  -- QUEUED|SENT|SUCCEEDED|FAILED|TIMED_OUT
  attempts    int NOT NULL DEFAULT 0,
  result      jsonb,
  error       text,
  created_at  timestamptz NOT NULL DEFAULT now(),
  executed_at timestamptz,
  completed_at timestamptz
);
CREATE INDEX idx_agent_tasks_server_status ON agent_tasks (server_id, status);
```

## 3. Retention & Privacy

- `server_metrics`: 7 days raw (prune job), aggregates 30 days.
- `connection_events`: 30 days raw.
- `connections`: 12 months.
- `audit_logs`: 12 months (configurable).
- `refresh_tokens`: cleanup of expired/revoked daily.
- Telemetry toggle: when disabled, `client_ip` is not recorded and usage
  counters are suppressed from analytics.
