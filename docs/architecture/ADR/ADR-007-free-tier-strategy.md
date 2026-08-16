# ADR-007: Free-tier infrastructure strategy

**Status:** Accepted (draft) — 2026-08-16

## Context

Initial implementation must run at near-zero cost: local dev on Windows and a
free US VPN region. Cloud must not be hard-coded.

## Decision

- **Dev**: local Windows + Docker Compose (Postgres 17, Redis 7, Prometheus,
  Grafana, Nginx).
- **First VPN region (US)**: Oracle Cloud **Always Free** VM — primary target
  `VM.Standard.A1.Flex` (2 OCPU / 12 GB after the June 2026 halving), fallback
  `VM.Standard.E2.1.Micro` (1/8 OCPU / 1 GB). Ubuntu 24.04, kernel WireGuard,
  agent. Documented OCI quirks: security-list rule + host iptables ACCEPT
  required for UDP 51820; capacity issues; idle-reclamation policy.
- Abstraction: `CloudProvider` interface; ship **`ManualServerProvider`**
  first (a server is defined by its attributes; registration via admin API).
  Future: Oracle/AWS/Azure adapters without business-logic changes.

## Constraints accepted (documented honestly)

- No HA, no SLA, bandwidth caps (OCI ~10 TB/mo outbound), single region
  initially, one control plane. Free tier may be reclaimed/slow/absent in a
  given region. See `docs/deployment/VPN_SERVER.md`.

## Consequences

- Zero-cost MVP is achievable and repeatable.
- Moving to paid VPSes later is additive (registry entries), not a rewrite.
- Any hard-coded OCI behavior is confined to infrastructure docs/scripts, not
  application code.