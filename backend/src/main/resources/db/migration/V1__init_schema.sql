-- OpenMesh VPN — initial schema
-- Reference: docs/architecture/DATABASE_SCHEMA.md

-- ============================================================
-- Identity & auth
-- ============================================================

CREATE TABLE users (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email         varchar(320) NOT NULL,
  password_hash varchar(255) NOT NULL,
  display_name  varchar(100) NOT NULL,
  email_verified_at timestamptz,
  status        varchar(20) NOT NULL DEFAULT 'ACTIVE',
  last_login_at timestamptz,
  privacy_telemetry_enabled boolean NOT NULL DEFAULT true,
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_users_email ON users (lower(email));

CREATE TABLE roles (
  id          varchar(30) PRIMARY KEY,
  description text
);

CREATE TABLE user_roles (
  user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role_id varchar(30) NOT NULL REFERENCES roles(id),
  PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
  id           uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id      uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash   varchar(64) NOT NULL,
  family_id    uuid NOT NULL,
  expires_at   timestamptz NOT NULL,
  revoked_at   timestamptz,
  replaced_by  uuid,
  ip_address   inet,
  user_agent   varchar(255),
  created_at   timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_refresh_hash ON refresh_tokens (token_hash);
CREATE INDEX idx_refresh_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_family ON refresh_tokens (family_id);

-- ============================================================
-- VPN servers & devices & peers
-- ============================================================

CREATE TABLE vpn_servers (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name            varchar(100) NOT NULL,
  country_code    varchar(2)  NOT NULL,
  region          varchar(100) NOT NULL,
  city            varchar(100),
  provider        varchar(50) NOT NULL,
  public_ip       inet NOT NULL,
  endpoint        varchar(255) NOT NULL,
  wireguard_public_key varchar(44) NOT NULL,
  interface_name  varchar(15) NOT NULL DEFAULT 'wg0',
  subnet_cidr     cidr NOT NULL,
  dns_servers     text[] NOT NULL DEFAULT '{10.100.0.1}',
  status          varchar(20) NOT NULL DEFAULT 'PROVISIONING',
  capacity_max_peers int NOT NULL DEFAULT 250,
  agent_token_hash   varchar(255),
  agent_last_seen_at timestamptz,
  agent_version      varchar(30),
  current_health_score smallint,
  last_health_check_at timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_servers_endpoint ON vpn_servers (endpoint);
CREATE INDEX idx_servers_status_country ON vpn_servers (status, country_code);

CREATE TABLE devices (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  name        varchar(100) NOT NULL,
  platform    varchar(30) NOT NULL,
  public_key  varchar(44) NOT NULL,
  vpn_address inet,
  server_id   uuid REFERENCES vpn_servers(id) ON DELETE SET NULL,
  status      varchar(20) NOT NULL DEFAULT 'REGISTERED',
  last_handshake_at timestamptz,
  last_seen_at      timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),
  updated_at  timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_devices_public_key ON devices (public_key);
CREATE INDEX idx_devices_user ON devices (user_id);
CREATE INDEX idx_devices_server ON devices (server_id);

CREATE TABLE vpn_peers (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  server_id     uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
  device_id     uuid NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
  public_key    varchar(44) NOT NULL,
  vpn_address   inet NOT NULL,
  status        varchar(20) NOT NULL DEFAULT 'PENDING',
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

CREATE TABLE vpn_routes (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  server_id  uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
  cidr       cidr NOT NULL,
  type       varchar(20) NOT NULL DEFAULT 'FULL',
  priority   int NOT NULL DEFAULT 100,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_routes_server_cidr ON vpn_routes (server_id, cidr);

-- ============================================================
-- Connections & telemetry
-- ============================================================

CREATE TABLE connections (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id       uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  device_id     uuid NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
  server_id     uuid REFERENCES vpn_servers(id) ON DELETE SET NULL,
  connected_at  timestamptz NOT NULL,
  disconnected_at timestamptz,
  bytes_up      bigint NOT NULL DEFAULT 0,
  bytes_down    bigint NOT NULL DEFAULT 0,
  status        varchar(20) NOT NULL,
  failure_reason varchar(255),
  client_ip     inet,
  created_at    timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_connections_user_time ON connections (user_id, connected_at DESC);
CREATE INDEX idx_connections_server ON connections (server_id, connected_at DESC);

CREATE TABLE connection_events (
  id            bigserial PRIMARY KEY,
  connection_id uuid NOT NULL REFERENCES connections(id) ON DELETE CASCADE,
  type          varchar(40) NOT NULL,
  payload       jsonb NOT NULL DEFAULT '{}',
  occurred_at   timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_conn_events_conn ON connection_events (connection_id, occurred_at);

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

-- ============================================================
-- Settings, DNS rules, audit, notifications
-- ============================================================

CREATE TABLE user_settings (
  user_id         uuid PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  preferred_country_code varchar(2),
  preferred_protocol varchar(20) DEFAULT 'WIREGUARD',
  privacy_features jsonb NOT NULL DEFAULT '{}',
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE dns_rules (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid REFERENCES users(id) ON DELETE CASCADE,
  domain     varchar(255) NOT NULL,
  action     varchar(10) NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_dns_rules_user ON dns_rules (user_id);

-- append-only: grant UPDATE/DELETE to a restricted role in production
CREATE TABLE audit_logs (
  id            bigserial PRIMARY KEY,
  actor_id      uuid,
  actor_role    varchar(30),
  action        varchar(100) NOT NULL,
  resource_type varchar(50),
  resource_id   uuid,
  ip_address    inet,
  user_agent    varchar(255),
  outcome       varchar(10) NOT NULL,
  metadata      jsonb NOT NULL DEFAULT '{}',
  occurred_at   timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_actor_time ON audit_logs (actor_id, occurred_at DESC);
CREATE INDEX idx_audit_action_time ON audit_logs (action, occurred_at DESC);

CREATE TABLE notifications (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  type       varchar(40) NOT NULL,
  title      varchar(200) NOT NULL,
  body       varchar(500),
  read_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_notifications_user_read ON notifications (user_id, read_at);

-- ============================================================
-- Agent tasks
-- ============================================================

CREATE TABLE agent_tasks (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  server_id   uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
  type        varchar(40) NOT NULL,
  payload     jsonb NOT NULL,
  status      varchar(20) NOT NULL DEFAULT 'QUEUED',
  attempts    int NOT NULL DEFAULT 0,
  result      jsonb,
  error       text,
  created_at  timestamptz NOT NULL DEFAULT now(),
  executed_at timestamptz,
  completed_at timestamptz
);

CREATE INDEX idx_agent_tasks_server_status ON agent_tasks (server_id, status);

-- ============================================================
-- Seed data
-- ============================================================

INSERT INTO roles (id, description) VALUES
  ('USER', 'Regular VPN user'),
  ('ADMIN', 'Platform administrator'),
  ('SERVER_OPERATOR', 'VPN server operator');