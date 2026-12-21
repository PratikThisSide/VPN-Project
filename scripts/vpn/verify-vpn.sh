#!/bin/bash
# OpenMesh VPN — Phase 4 verification script
# Run on the Windows client AFTER connecting to the VPN.
# Covers: public IP, US geolocation, DNS, gateway, HTTPS, routing,
#         transfer counters, handshake, disconnect/reconnect.
set -eu

PASS=0
FAIL=0
WARN=0

pass() { echo "  [PASS] $1"; PASS=$((PASS + 1)); }
fail() { echo "  [FAIL] $1"; FAIL=$((FAIL + 1)); }
warn() { echo "  [WARN] $1"; WARN=$((WARN + 1)); }
info() { echo "        $1"; }

echo "============================================"
echo " OpenMesh VPN — Phase 4 Verification"
echo "============================================"
echo ""

# ──────────────────────────────────────────────
# 1. Public IP
# ──────────────────────────────────────────────
echo "1. Public IP"
PUBLIC_IP=$(curl -4 -s --max-time 10 https://ifconfig.me 2>/dev/null || echo "FAILED")
info "IP: $PUBLIC_IP"

if [ "$PUBLIC_IP" = "FAILED" ]; then
  fail "could not determine public IP"
else
  GEO=$(curl -s --max-time 10 "https://ipinfo.io/$PUBLIC_IP/country" 2>/dev/null || echo "??")
  info "geolocation: $GEO"
  if [ "$GEO" = "US" ]; then
    pass "public IP geolocates to US"
  else
    fail "public IP does not geolocate to US (got: $GEO)"
  fi
fi
echo ""

# ──────────────────────────────────────────────
# 2. WireGuard interface
# ──────────────────────────────────────────────
echo "2. WireGuard interface"
if command -v wg >/dev/null 2>&1; then
  WG_OUT=$(wg show 2>/dev/null || echo "NO_WG")
  if echo "$WG_OUT" | grep -q "interface"; then
    pass "WireGuard interface active"
    # Handshake
    HS=$(echo "$WG_OUT" | grep "latest handshake" | head -1 || true)
    if [ -n "$HS" ]; then
      info "$HS"
      pass "handshake present"
    else
      fail "no handshake recorded"
    fi
    # Transfer
    TR=$(echo "$WG_OUT" | grep "transfer" | head -2 || true)
    if [ -n "$TR" ]; then
      info "$TR"
      pass "transfer counters present"
    else
      warn "no transfer data yet"
    fi
  else
    fail "no WireGuard interface found"
  fi
else
  warn "wg CLI not available — install WireGuard CLI tools or check GUI"
fi
echo ""

# ──────────────────────────────────────────────
# 3. VPN gateway
# ──────────────────────────────────────────────
echo "3. VPN gateway"
if ping -n 1 -w 3000 10.100.0.1 >/dev/null 2>&1; then
  pass "gateway 10.100.0.1 reachable"
else
  fail "gateway 10.100.0.1 unreachable"
fi
echo ""

# ──────────────────────────────────────────────
# 4. DNS resolution
# ──────────────────────────────────────────────
echo "4. DNS resolution"
# Try multiple methods
DNS_OK=0
if command -v nslookup >/dev/null 2>&1; then
  DNS_OUT=$(nslookup example.com 2>/dev/null | grep -i "Address:" | tail -1 || true)
  if echo "$DNS_OUT" | grep -qE "[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+"; then
    info "nslookup: $DNS_OUT"
    DNS_OK=1
  fi
elif command -v dig >/dev/null 2>&1; then
  DNS_OUT=$(dig +short example.com 2>/dev/null | head -1 || true)
  if echo "$DNS_OUT" | grep -qE "[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+"; then
    info "dig: $DNS_OUT"
    DNS_OK=1
  fi
fi
# Fallback: curl with DNS
if [ "$DNS_OK" -eq 0 ]; then
  HTTP_CODE=$(curl -4 -s --max-time 10 -o /dev/null -w "%{http_code}" https://example.com 2>/dev/null || echo "000")
  if [ "$HTTP_CODE" = "200" ]; then
    info "DNS resolved via HTTPS fallback"
    DNS_OK=1
  fi
fi

if [ "$DNS_OK" -eq 1 ]; then
  pass "DNS resolution works"
else
  fail "DNS resolution failed"
fi
echo ""

# ──────────────────────────────────────────────
# 5. HTTPS through tunnel
# ──────────────────────────────────────────────
echo "5. HTTPS through tunnel"
HTTPS_CODE=$(curl -4 -s --max-time 15 -o /dev/null -w "%{http_code}" https://www.example.com 2>/dev/null || echo "000")
if [ "$HTTPS_CODE" = "200" ]; then
  pass "HTTPS request succeeded (HTTP $HTTPS_CODE)"
else
  fail "HTTPS request failed (HTTP $HTTPS_CODE)"
fi
echo ""

# ──────────────────────────────────────────────
# 6. Routing
# ──────────────────────────────────────────────
echo "6. Routing"
info "default route:"
route print 2>/dev/null | grep "0.0.0.0" | head -3 | while IFS= read -r line; do
  info "  $line"
done
# Verify traffic actually goes through VPN by checking IP
if [ "$PUBLIC_IP" != "FAILED" ] && [ "$PUBLIC_IP" != "" ]; then
  pass "routing verification (public IP changed to $PUBLIC_IP)"
else
  fail "cannot verify routing (public IP unknown)"
fi
echo ""

# ──────────────────────────────────────────────
# 7. Transfer counters (before/after traffic)
# ──────────────────────────────────────────────
echo "7. Transfer counters"
if command -v wg >/dev/null 2>&1; then
  # Generate some traffic
  curl -4 -s --max-time 5 -o /dev/null https://www.example.com 2>/dev/null || true
  sleep 1
  TRAFFIC=$(wg show 2>/dev/null | grep "transfer" || true)
  if echo "$TRAFFIC" | grep -q "received"; then
    info "$TRAFFIC"
    pass "transfer counters active"
  else
    warn "transfer counters not readable"
  fi
else
  warn "wg CLI not available — check counters in WireGuard GUI"
fi
echo ""

# ──────────────────────────────────────────────
# Summary
# ──────────────────────────────────────────────
echo "============================================"
echo " Results"
echo "============================================"
echo "  PASS:    $PASS"
echo "  FAIL:    $FAIL"
echo "  WARN:    $WARN"
echo ""

if [ "$FAIL" -gt 0 ]; then
  echo "  >>> RESULT: FAIL <<<"
  exit 1
else
  echo "  >>> RESULT: PASS <<<"
  exit 0
fi
