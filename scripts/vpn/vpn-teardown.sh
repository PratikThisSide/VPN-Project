#!/bin/bash
# OpenMesh VPN — Teardown (runs on the VPS)
# Usage: ssh root@<VPS_IP> 'bash -s' < vpn-teardown.sh
#
# Stops WireGuard, removes configuration, disables forwarding.
set -eu

WG_INTERFACE="${WG_INTERFACE:-wg0}"
WG_PORT="${WG_PORT:-51820}"

echo "=== OpenMesh VPN teardown ==="

echo "[1/3] stopping $WG_INTERFACE..."
systemctl stop wg-quick@$WG_INTERFACE 2>/dev/null || true
systemctl disable wg-quick@$WG_INTERFACE 2>/dev/null || true

echo "[2/3] removing configuration..."
rm -f /etc/wireguard/$WG_INTERFACE.conf

echo "[3/3] disabling IP forwarding..."
rm -f /etc/sysctl.d/99-openmesh-wg.conf
sysctl --system >/dev/null 2>&1

echo ""
echo "=== teardown complete ==="
echo "WireGuard has been stopped and removed."
echo "UFW rules for $WG_PORT/udp remain (remove manually if needed)."
