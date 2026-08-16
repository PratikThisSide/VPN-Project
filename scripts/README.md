# scripts/

Provisioning and helper scripts for OpenMesh VPN.

Planned additions:

- `provision-vpn-server.sh` — Ubuntu WireGuard server bootstrap (Phase 4)
- `build-agent.sh` — build the vpn-agent static binary (Phase 5)
- `check-secrets.sh` — pre-commit scan for key material (all phases)
- `install-tools.ps1` — local dev toolchain bootstrap (JDK 21, Maven, Go)

This project is developed from Git Bash on Windows but targets Linux servers;
Shell scripts must stay POSIX-compatible (`#!/bin/sh` where possible).