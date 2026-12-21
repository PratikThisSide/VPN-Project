# OpenMesh VPN — Phase 4 Scripts

WireGuard data-plane provisioning, configuration, and verification.

Follow the [server deployment guide](../../docs/deployment/VPN_SERVER.md)
to generate keys, configure the server, import a peer profile, and verify the tunnel.

## Files

| File | Purpose |
|---|---|
| `generate-keys.sh` | Generate server + client key pairs + preshared key |
| `vpn-server-setup.sh` | Server-side setup (runs on VPS via SSH) |
| `generate-client-config.sh` | Generate Windows client .conf file |
| `verify-vpn.sh` | Post-connection verification |
| `vpn-teardown.sh` | Remove WireGuard from server |

## Secrets

The example writes keys to `.wg-keys/` (git-ignored). A placeholder-only
[client configuration](../../infrastructure/wireguard/openmesh-client.conf.example)
is available for reference.
**Never commit private keys, preshared keys, or client configs.**

## VPN parameters

| Parameter | Value |
|---|---|
| Subnet | `10.100.0.0/24` |
| Server VPN IP | `10.100.0.1` |
| Client VPN IP | `10.100.0.2` |
| WireGuard port | `51820/UDP` |
| DNS (client) | `1.1.1.1, 1.0.0.1` |
| MTU | default (1420 recommended for most setups) |
