# OpenMesh VPN — VPN Server Deployment (US region, free tier)

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |
| Target | Ubuntu 24.04 VM in the US with public IPv4 |

---

## 1. Recommended free-tier options (2026, verified via research)

| Provider | Shape | Strengths | Known limitations |
|---|---|---|---|
| Oracle Cloud Always Free | `VM.Standard.A1.Flex` (Ampere ARM, **2 OCPU / 12 GB** — halved June 2026) or `VM.Standard.E2.1.Micro` (AMD, 1/8 OCPU / 1 GB) | Truly free, public IPv4, ~10 TB/mo outbound | Free resources only in home region; "out of host capacity" errors in busy regions; **idle-instance reclamation** possible; free compute halved June 2026 |
| Google Cloud Free Tier | `e2-micro` (us-west1/us-central1/us-east1) | Free 1 GB VM, 30 GB disk | Bandwidth limited (1 GB/mo egress out of NA — **not enough for a VPN**); only in 3 US regions; account needs card |
| AWS Free Tier | `t3.micro` ×12 months | Generous try-before-pay | **12 months only**, egress ~100 GB/mo free, then paid; not "always free" |
| Home server (optional) | any PC/board | No cloud cost | CGNAT/dynamic IP issues; upload bandwidth of home ISP; not "cloud" — dev/testing only |

**Primary plan: Oracle Cloud Always Free in a US home region**
(e.g., Phoenix/Ashburn). If Ampere capacity fails repeatedly, use the
`E2.1.Micro` AMD shape — fine for single-user testing, weak for many peers.
Alternative fallback budget option: any cheap KVM VPS (e.g., Hetzner ~€4/mo)
for reliable 24/7 operation — free tiers are not an SLA.

## 2. Honest limitations (must be understood before signup)

- Free tiers are **not production-grade**: no uptime guarantee, possible
  instance reclamation, capacity unavailability, per-account bandwidth caps.
- One small VM ≈ a handful of concurrent peers; throughput limited by
  50 Mbps-class shapes and single-user home connections. This is a personal
  /small-team platform, not an unlimited consumer VPN.
- VPN latency is governed by physical distance and internet congestion —
  the platform cannot fix physics; "US is slow from Paris" is geography.
- Free-tier IPs may appear on some spam/VPN lists; streaming sites may block
  datacenter IPs. Documented, not "featured".

## 3. Quick start (scripted)

Generate a local key set with `bash scripts/vpn/generate-keys.sh .wg-keys`.
The output stays in `.wg-keys/` (git-ignored).

| Key | File | Purpose |
|---|---|---|
| Server private | `.wg-keys/server.key` | Stays on server only, never shared |
| Server public | `.wg-keys/server.pub` | Shared with clients |
| Client private | `.wg-keys/client.key` | Stays on client only, never shared |
| Client public | `.wg-keys/client.pub` | Added as peer on server |
| Preshared key | `.wg-keys/preshared.key` | Extra symmetric encryption layer |

See the [client config example](../../infrastructure/wireguard/openmesh-client.conf.example) for the expected fields.

### Full provisioning workflow

```bash
# 1. Provision a US VPS (see section 1 — Oracle Cloud Always Free recommended)
#    Note the public IPv4 address.

# 2. Set up the server remotely:
SERVER_PRIVKEY=$(cat .wg-keys/server.key)
CLIENT_PUBKEY=$(cat .wg-keys/client.pub)
CLIENT_PSK=$(cat .wg-keys/preshared.key)
VPS_IP='your-vps-public-ip'
{
  printf "export SERVER_PRIVKEY='%s'\n" "$SERVER_PRIVKEY"
  printf "export CLIENT_PUBKEY='%s'\n" "$CLIENT_PUBKEY"
  printf "export CLIENT_PSK='%s'\n" "$CLIENT_PSK"
  cat scripts/vpn/vpn-server-setup.sh
} | ssh "root@$VPS_IP" 'bash -s'

# 3. Generate client config with real server IP:
bash scripts/vpn/generate-client-config.sh \
  "$(cat .wg-keys/server.pub)" \
  "$(cat .wg-keys/client.key)" \
  "$VPS_IP" \
  "$(cat .wg-keys/preshared.key)"

# 4. Import openmesh-client.conf into WireGuard on Windows
#    (WireGuard GUI → Import tunnel(s) from file)

# 5. Connect and verify:
bash scripts/vpn/verify-vpn.sh
```

## 4. Manual provisioning steps (if not using scripts)

```bash
# 1. Create the instance (OCI console or CLI)
#    Image: Ubuntu 24.04 (or 22.04), shape as above, US home region.
#    Add SSH key; note the public IPv4.

# 2. OCI network: VCN security list — add ingress rule:
#    Source 0.0.0.0/0, UDP, port 51820.

# 3. SSH in, install + fix firewall (OCI images ship an iptables REJECT):
sudo apt update && sudo apt install -y wireguard wireguard-tools
sudo iptables -I INPUT 6 -p udp --dport 51820 -j ACCEPT
sudo netfilter-persistent save

# 4. Enable forwarding + NAT:
echo 'net.ipv4.ip_forward=1' | sudo tee /etc/sysctl.d/99-wg.conf
sudo sysctl --system
# iptables masquerade (via wg-quick PostUp or persistent rule)
```

## 5. WireGuard server layout (used by the agent)

```ini
# /etc/wireguard/wg0.conf  (server side)
[Interface]
Address = 10.100.0.1/24
ListenPort = 51820
PrivateKey = <server-key>          # NEVER send to control plane
PostUp   = iptables -A FORWARD -i %i -j ACCEPT; iptables -t nat -A POSTROUTING -o eth0 -j MASQUERADE
PostDown = iptables -D FORWARD -i %i -j ACCEPT; iptables -t nat -D POSTROUTING -o eth0 -j MASQUERADE

[Peer]   # added/removed by the OpenMesh agent (wgctrl/netlink)
PublicKey = <client-public-key>
AllowedIPs = 10.100.0.2/32
```

- The control plane stores the **server public key** only (registry).
- The agent is the only component that mutates `wg0`.
- VPN DNS on the server: dnsmasq listening on 10.100.0.1 (Phase 9), upstreams
  configurable; `AllowedIPs` client-side includes DNS + 0.0.0.0/0.

## 6. Agent installation

```bash
# build locally (requires Go 1.22+):  cd vpn-agent && go build ./cmd/agent
# ship the static binary to the VM; install as systemd unit:
#   /opt/openmesh/agent  +  /etc/openmesh/agent.env
```

```env
# agent.env (on the server — kept root-only)
OPENMESH_CONTROL_PLANE_URL=https://control.example.com
OPENMESH_AGENT_TOKEN=<issued-once-at-registration>
OPENMESH_WG_INTERFACE=wg0
OPENMESH_POLL_INTERVAL=5s
```

Then register the server in the admin API (`POST /api/v1/admin/servers` →
`POST /api/v1/admin/servers/{id}/register-agent` → token shown once → start
agent).

## 7. Phase 4 verification checklist (real end-to-end)

```bash
sudo wg show                        # peer present
# from client: import config, connect
curl ifconfig.me / ipconfig          # public IP = VPN server IP (leak-free)
dig @10.100.0.1 example.com         # VPN DNS works
# speedtest / raw download; record up/down; verify disconnect/reconnect
```

Only after this checklist passes is the VPN claimed to work (Rule 10).

## 8. Firewall summary (server)

| Port | Proto | Purpose | Source |
|---|---|---|---|
| 51820 | UDP | WireGuard tunnel | 0.0.0.0/0 (or client ranges) |
| 22 | TCP | SSH (restrict to admin IP) | admin ranges only |
| 80/443 | TCP | (optional) agent/panel TLS — prefer control plane elsewhere | — |
| everything else | — | closed | — |
