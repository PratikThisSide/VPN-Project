-- OpenMesh VPN — device & node management (phase 3)
--
-- vpn_servers and devices already exist from V1. This migration:
--   1. introduces agent_identities (dedicated agent credentials per node)
--   2. tightens device/vpn_servers status to explicit state models
--   3. aligns inet/cidr columns with plain-text mappings used by the control
--      plane (same approach as V2's ip_address alignment)

CREATE TABLE agent_identities (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  server_id   uuid NOT NULL REFERENCES vpn_servers(id) ON DELETE CASCADE,
  token_hash  varchar(64) NOT NULL,
  status      varchar(20) NOT NULL DEFAULT 'ACTIVE',
  last_seen_at timestamptz,
  created_at  timestamptz NOT NULL DEFAULT now(),
  revoked_at  timestamptz
);

CREATE UNIQUE INDEX uq_agent_identities_token_hash ON agent_identities (token_hash);
CREATE INDEX idx_agent_identities_server_status ON agent_identities (server_id, status);

-- Explicit device state model
ALTER TABLE devices ADD CONSTRAINT ck_devices_status CHECK (status IN ('ACTIVE', 'REVOKED'));
ALTER TABLE devices ALTER COLUMN status SET DEFAULT 'ACTIVE';
ALTER TABLE devices ADD COLUMN revoked_at timestamptz;

-- Explicit node lifecycle
ALTER TABLE vpn_servers ADD CONSTRAINT ck_vpn_servers_status CHECK (
  status IN ('PROVISIONING', 'ACTIVE', 'DRAINING', 'OFFLINE', 'DECOMMISSIONED'));

-- Align network-ish columns with entity mappings (text, not inet/cidr)
ALTER TABLE vpn_servers ALTER COLUMN public_ip TYPE varchar(64) USING public_ip::text;
ALTER TABLE vpn_servers ALTER COLUMN subnet_cidr TYPE varchar(64) USING subnet_cidr::text;