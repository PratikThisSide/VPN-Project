# vpn-agent/

Lightweight Linux agent that runs on each WireGuard VPN server.

Planned for Phase 5 of the implementation plan. See
[ADR-002](../docs/architecture/ADR/ADR-002-agent-communication.md) and
[ADR-003](../docs/architecture/ADR/ADR-003-agent-language.md).

- Language: Go (1.22+), single static binary
- WireGuard control: `golang.zx2c4.com/wireguard/wgctrl` (netlink, no shell)
- Communication: outbound HTTPS polling to the control plane
  (`/internal/agent/v1/*`), bearer-token authentication; no public ports.

## Layout (planned)

```text
cmd/agent/main.go
internal/
├── config/     env-based configuration
├── wireguard/  wgctrl adapter (peer add/remove/status, traffic)
├── metrics/    gopsutil: CPU, RAM, disk, network
├── client/     HTTPS client to the control plane
├── tasks/      poller + executor + result reporting
└── state/      local peer cache
```