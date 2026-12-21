# Operations scripts

| Folder | Entry point | Purpose |
| --- | --- | --- |
| [infrastructure](infrastructure/) | `bash scripts/infrastructure/render.sh` | Render the Prometheus scrape configuration from `infrastructure/.env`. |
| [vpn](vpn/) | [WireGuard workflow](vpn/README.md) | Generate local keys and client configs, provision a server, and verify a tunnel. |

Run these commands from the repository root using Bash. The [local setup guide](../docs/deployment/LOCAL.md) covers the Compose stack and control plane.
