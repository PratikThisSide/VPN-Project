#!/bin/bash
# OpenMesh VPN — Generate client configuration
# Usage: generate-client-config.sh <server_pubkey> <client_privkey> <server_ip> [preshared_key]
#
# Produces a .conf file ready for import into WireGuard on Windows.
set -eu

SERVER_PUBKEY="${1:?usage: generate-client-config.sh <server_pubkey> <client_privkey> <server_ip> [psk]}"
CLIENT_PRIVKEY="${2:?missing client private key}"
SERVER_IP="${3:?missing server public IP}"
CLIENT_PSK="${4:-}"
WG_PORT="${WG_PORT:-51820}"
VPN_CLIENT_ADDR="${VPN_CLIENT_ADDR:-10.100.0.2/32}"
VPN_DNS="${VPN_DNS:-1.1.1.1, 1.0.0.1}"

OUT_FILE="${5:-openmesh-client.conf}"

PSK_BLOCK=""
if [ -n "$CLIENT_PSK" ]; then
  PSK_BLOCK="PresharedKey = $CLIENT_PSK"
fi

cat > "$OUT_FILE" <<EOF
[Interface]
PrivateKey = $CLIENT_PRIVKEY
Address = $VPN_CLIENT_ADDR
DNS = $VPN_DNS

[Peer]
PublicKey = $SERVER_PUBKEY
$PSK_BLOCK
Endpoint = $SERVER_IP:$WG_PORT
AllowedIPs = 0.0.0.0/0, ::/0
PersistentKeepalive = 25
EOF

echo "client config written to $OUT_FILE"
echo ""
echo "IMPORTANT: $OUT_FILE contains your private key."
echo "  - Do NOT commit this file to Git."
echo "  - Import it into WireGuard on Windows, then delete the file."
echo "  - Or keep it in a secure location."
