#!/bin/bash
# OpenMesh VPN — WireGuard key generation
# Generates server and client key pairs. Secrets are written to a local
# directory that is git-ignored. NEVER commit generated key files.
set -eu

OUT_DIR="${1:-.wg-keys}"
mkdir -p "$OUT_DIR"
chmod 700 "$OUT_DIR"

echo "generating keys into $OUT_DIR"

# --- Server keys ---
if [ ! -f "$OUT_DIR/server.key" ]; then
  wg genkey | tee "$OUT_DIR/server.key" | wg pubkey > "$OUT_DIR/server.pub"
  chmod 600 "$OUT_DIR/server.key"
  echo "  server:  $(cat "$OUT_DIR/server.pub")"
else
  echo "  server key exists, skipping"
fi

# --- Client keys ---
if [ ! -f "$OUT_DIR/client.key" ]; then
  wg genkey | tee "$OUT_DIR/client.key" | wg pubkey > "$OUT_DIR/client.pub"
  chmod 600 "$OUT_DIR/client.key"
  echo "  client:  $(cat "$OUT_DIR/client.pub")"
else
  echo "  client key exists, skipping"
fi

# --- Preshared key ---
if [ ! -f "$OUT_DIR/preshared.key" ]; then
  wg genpsk > "$OUT_DIR/preshared.key"
  chmod 600 "$OUT_DIR/preshared.key"
  echo "  psk:     generated"
else
  echo "  psk exists, skipping"
fi

echo ""
echo "keys written to $OUT_DIR/"
echo "  server.key   (private — NEVER commit)"
echo "  server.pub   (public — safe to share)"
echo "  client.key   (private — NEVER commit)"
echo "  client.pub   (public — safe to share)"
echo "  preshared.key (secret — NEVER commit)"
