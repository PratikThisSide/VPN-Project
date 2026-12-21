#!/bin/bash
# OpenMesh VPN — Server bootstrap (runs on the Ubuntu VPS)
#
# See docs/deployment/VPN_SERVER.md for the SSH provisioning workflow.
#
# Prerequisites:
#   - Ubuntu 22.04/24.04 with SSH access
#   - Root or sudo access
#   - Keys generated locally (generate-keys.sh)
#
# This script:
#   1. Installs WireGuard
#   2. Enables IPv4 forwarding
#   3. Configures NAT/masquerading
#   4. Configures firewall (UFW)
#   5. Writes wg0.conf
#   6. Starts WireGuard
set -eu

# ──────────────────────────────────────────────
# Configuration — edit these or pass as env vars
# ──────────────────────────────────────────────
WG_PORT="${WG_PORT:-51820}"
VPN_SUBNET="${VPN_SUBNET:-10.100.0.0/24}"
VPN_ADDR="${VPN_ADDR:-10.100.0.1/24}"
SERVER_PRIVKEY="${SERVER_PRIVKEY:?ERROR: SERVER_PRIVKEY must be provided}"
CLIENT_PUBKEY="${CLIENT_PUBKEY:?ERROR: CLIENT_PUBKEY must be provided}"
CLIENT_PSK="${CLIENT_PSK:-}"
CLIENT_ALLOWED="${CLIENT_ALLOWED:-10.100.0.2/32}"
WG_INTERFACE="${WG_INTERFACE:-wg0}"

# Auto-detect the default outbound interface
DEFAULT_IF=$(ip route show default | awk '/default/{print $5; exit}')
if [ -z "$DEFAULT_IF" ]; then
  echo "ERROR: cannot detect default interface" >&2
  exit 1
fi

echo "=== OpenMesh VPN server setup ==="
echo "  interface:    $DEFAULT_IF"
echo "  WG port:      $WG_PORT"
echo "  VPN subnet:   $VPN_SUBNET"
echo "  VPN address:  $VPN_ADDR"
echo "  WG device:    $WG_INTERFACE"
echo ""

# ──────────────────────────────────────────────
# 1. Install WireGuard
# ──────────────────────────────────────────────
echo "[1/6] installing wireguard..."
apt-get update -qq
apt-get install -y -qq wireguard wireguard-tools ufw jq curl >/dev/null 2>&1
echo "  installed: $(wg version)"

# ──────────────────────────────────────────────
# 2. Enable IPv4 forwarding
# ──────────────────────────────────────────────
echo "[2/6] enabling IPv4 forwarding..."
cat > /etc/sysctl.d/99-openmesh-wg.conf <<EOF
net.ipv4.ip_forward = 1
EOF
sysctl --system >/dev/null 2>&1
if [ "$(cat /proc/sys/net/ipv4/ip_forward)" = "1" ]; then
  echo "  ip_forward = 1  ✓"
else
  echo "  ERROR: ip_forward not enabled" >&2
  exit 1
fi

# ──────────────────────────────────────────────
# 3. Configure firewall
# ──────────────────────────────────────────────
echo "[3/6] configuring firewall..."
ufw --force reset >/dev/null 2>&1
ufw default deny incoming >/dev/null 2>&1
ufw default allow outgoing >/dev/null 2>&1
ufw allow 22/tcp >/dev/null 2>&1
ufw allow "$WG_PORT/udp" >/dev/null 2>&1
ufw --force enable >/dev/null 2>&1
echo "  UFW: 22/tcp + $WG_PORT/udp allowed, all else denied"

# ──────────────────────────────────────────────
# 4. Write WireGuard configuration
# ──────────────────────────────────────────────
echo "[4/6] writing $WG_INTERFACE.conf..."

# Build peer section (PSK only if provided)
PEER_SECTION="PublicKey = $CLIENT_PUBKEY"
if [ -n "$CLIENT_PSK" ]; then
  PEER_SECTION="${PEER_SECTION}
PresharedKey = $CLIENT_PSK"
fi
PEER_SECTION="${PEER_SECTION}
AllowedIPs = $CLIENT_ALLOWED"

cat > /etc/wireguard/$WG_INTERFACE.conf <<EOF
[Interface]
Address = $VPN_ADDR
ListenPort = $WG_PORT
PrivateKey = $SERVER_PRIVKEY
PostUp   = iptables -A FORWARD -i $WG_INTERFACE -j ACCEPT; iptables -t nat -A POSTROUTING -o $DEFAULT_IF -j MASQUERADE
PostDown = iptables -D FORWARD -i $WG_INTERFACE -j ACCEPT; iptables -t nat -D POSTROUTING -o $DEFAULT_IF -j MASQUERADE

[Peer]
${PEER_SECTION}
EOF

chmod 600 /etc/wireguard/$WG_INTERFACE.conf
echo "  written ✓"

# ──────────────────────────────────────────────
# 5. Start WireGuard
# ──────────────────────────────────────────────
echo "[5/6] starting $WG_INTERFACE..."
systemctl enable wg-quick@$WG_INTERFACE >/dev/null 2>&1
systemctl restart wg-quick@$WG_INTERFACE 2>/dev/null || {
  # If restart fails (interface already up), bring up fresh
  wg-quick down $WG_INTERFACE 2>/dev/null || true
  wg-quick up $WG_INTERFACE
}
sleep 1

# ──────────────────────────────────────────────
# 6. Verify
# ──────────────────────────────────────────────
echo "[6/6] verifying..."
echo ""
echo "--- wg show ---"
wg show $WG_INTERFACE
echo ""
echo "--- interface addresses ---"
ip addr show $WG_INTERFACE | grep inet
echo ""
echo "--- forwarding ---"
echo "  ip_forward = $(cat /proc/sys/net/ipv4/ip_forward)"
echo ""
echo "--- public IP ---"
curl -s --max-time 5 https://ifconfig.me || echo "(could not determine)"
echo ""
echo ""
echo "=== setup complete ==="
echo "Server is listening on UDP port $WG_PORT"
echo "Add the client peer via the control plane or manually:"
echo "  wg set $WG_INTERFACE peer $CLIENT_PUBKEY allowed-ips $CLIENT_ALLOWED"
