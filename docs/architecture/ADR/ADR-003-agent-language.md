# ADR-003: vpn-agent implementation language & WireGuard control

**Status:** Accepted (draft) — 2026-08-16

## Context

The agent runs on free-tier VMs (e.g., OCI `VM.Standard.E2.1.Micro`: 1/8 OCPU,
1 GB RAM alongside the WireGuard kernel module). It must manipulate WireGuard
safely: no shell, no injection surface, minimal footprint. A Spring Boot agent
(≈250 MB JVM, slow cold start on a micro instance) is operationally poor.

## Decision

Write the agent in **Go (1.22+)** as a single static binary, using
**`golang.zx2c4.com/wireguard/wgctrl` (MIT)** — direct netlink control, no
shell, no `wg` process dependency for mutations.

- Peer create/remove/disable/status and traffic via wgctrl.
- System metrics via `gopsutil` (BSD-3).
- Control-plane client: Go standard library.

**Documented fallback** (for environments without Go): a Java/ProcessBuilder
adapter around `wg`/`wg-quick` implementing the same task contract with
allowlists and argument arrays (already required by THREAT_MODEL §4). Either
way, the agent executes only allowlisted task types.

## Alternatives considered

- Java/Spring Boot agent: rejected — resource footprint on free tier;
  JVM startup latency for health collection.
- Python agent: rejected — dependency management on servers, packaging risk.
- Make the control plane talk to `wg` directly over SSH: rejected (ADR-002).

## Consequences

- Two languages in the repo (Java + Go) — accepted cost, isolated to the tiny
  agent surface; wgctrl is the safest WireGuard control path available.
- Agent builds with `go build`; released as static binary; versions reported
  in heartbeat.
- One extra toolchain (Go) required for `vpn-agent/` development only.