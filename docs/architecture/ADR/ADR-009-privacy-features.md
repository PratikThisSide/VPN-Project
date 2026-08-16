# ADR-009: Privacy features (DNS, ad-blocking, kill switch)

**Status:** Accepted (draft) — 2026-08-16

## Context

DNS protection, ad/tracker blocking, and kill switch have real platform
constraints. The MVP must not fake any of them.

## Decision

- **VPN DNS**: config delivered with peer config; provider selectable
  (Cloudflare / Google / Quad9 / custom / server-resolver) in settings. No
  hard-coded single provider.
- **Ad/tracker blocking**: DNS-level only, on the VPN server (dnsmasq or
  equivalent with a blocklist) — **never HTTPS MITM**. Per-user toggle; global
  rules default OFF. LAN-side or client-side blocklists are out of MVP scope.
- **DNS/IPv6 leak detection**: diagnostics checks (Phase 9).
- **Kill switch**: platform-gated. Windows/Linux/Android differ; MVP ships a
  **per-platform feasibility report**, and implements a kill switch only where
  it is safe and testable (default: Linux server-side route guardrails only;
  client kill switch evaluated per platform, likely deferred). It is
  explicitly documented that a server-side setting does not equal a client
  kill switch.

## Consequences

- No feature ships with fake semantics (Rule 1/10).
- Ad-blocking efficacy is limited to DNS-discoverable domains — documented.
- Kill-switch support is an explicit roadmap decision per platform, not a
  silent omission.