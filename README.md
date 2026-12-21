<div align="center">
  <img src="docs/assets/readme/hero.png" alt="OpenMesh VPN network illustration showing a central node with satellite endpoints" width="100%">
  <h1>OpenMesh VPN</h1>
  <p>A self-hosted management platform for WireGuard networks.</p>
  <p>
    <a href="#run-locally"><strong>Quickstart</strong></a> ·
    <a href="#architecture"><strong>Architecture</strong></a> ·
    <a href="#repository-map"><strong>Repository map</strong></a> ·
    <a href="#documentation"><strong>Documentation</strong></a>
  </p>
  <img src="docs/assets/readme/stack.png" alt="Java 21, Spring Boot, WireGuard, PostgreSQL, Redis, Docker Compose" width="800">
</div>

## What’s here

| Area | State | Explore |
| --- | --- | --- |
| Accounts and sessions | Implemented | Registration, sign-in, refresh-token rotation, roles, and account recovery in the [control plane](backend/). |
| Devices and nodes | Implemented | Device registration, node lifecycle, and the [agent heartbeat API](backend/src/main/java/com/openmesh/vpn/api/agent/). |
| WireGuard tunnel | Provisioning scripts available | Follow the [server setup and verification guide](docs/deployment/VPN_SERVER.md) to validate your own tunnel. |
| Dashboard and Linux agent | Planned | See the [React dashboard](frontend/) and [Go agent](vpn-agent/) design notes. |

## Architecture

<img src="docs/assets/readme/architecture.png" alt="Clients and operators use the Spring Boot API, which stores state in PostgreSQL and uses Redis. Prometheus scrapes the API and feeds Grafana. The WireGuard tunnel carries client packets directly to the VPN server." width="100%">

<details>
<summary><strong>Follow a management request</strong></summary>

The Spring Boot API handles accounts, devices, and node state. PostgreSQL stores the records, Redis supports API rate limiting, and the heartbeat endpoint updates node status. The [API specification](docs/architecture/API_SPEC.md) covers the request and response shapes.

</details>

<details>
<summary><strong>Follow a VPN packet</strong></summary>

A WireGuard client sends packets through its tunnel directly to the WireGuard server. The [deployment guide](docs/deployment/VPN_SERVER.md) explains how to configure a peer and verify its handshake, routing, and DNS.

</details>

<details>
<summary><strong>Follow an infrastructure metric</strong></summary>

Prometheus scrapes the control plane’s Actuator metrics. Grafana uses the provisioned Prometheus data source. The [Compose stack](infrastructure/) contains both services.

</details>

## Run locally

Use **JDK 21**, **Docker Compose**, and **Bash**. On Windows, run the commands in Git Bash from the repository root.

```bash
test -f backend/.env || cp backend/.env.example backend/.env
test -f infrastructure/.env || cp infrastructure/.env.example infrastructure/.env

bash scripts/infrastructure/render.sh
docker compose --project-directory infrastructure up -d

cd backend
set -a
. ./.env
set +a
bash ./mvnw spring-boot:run
```

Replace the `JWT_SECRET` placeholder in `backend/.env` with a local secret before starting the backend. The [local development guide](docs/deployment/LOCAL.md) covers configuration and tests.

| Local service | Open |
| --- | --- |
| Control plane | [Health check](http://localhost:8081/actuator/health) · [Swagger UI](http://localhost:8081/swagger-ui.html) |
| Metrics | [Prometheus](http://localhost:9090) · [Grafana](http://localhost:3000) |

## Repository map

```text
OpenMesh VPN/
├── backend/                 Spring Boot control plane and Maven wrapper
│   └── src/                 Java source, Flyway migrations, and tests
├── frontend/                React dashboard design
├── vpn-agent/               Linux agent design
├── infrastructure/          Compose and service configuration
│   ├── grafana/             Dashboard and data source provisioning
│   ├── nginx/               Reverse proxy template
│   ├── prometheus/          Scrape configuration template
│   └── wireguard/           Placeholder client configuration
├── scripts/
│   ├── infrastructure/      Monitoring configuration renderer
│   └── vpn/                 WireGuard provisioning and verification
└── docs/
    ├── architecture/       Design, API, security, and decision records
    ├── deployment/         Local and server setup
    ├── assets/readme/       README artwork
    └── showcase/           Project landing page assets
```

## Documentation

| Start with | Read more |
| --- | --- |
| **Build and run** | [Local development](docs/deployment/LOCAL.md) · [WireGuard server](docs/deployment/VPN_SERVER.md) · [Operations scripts](scripts/) |
| **Explore the design** | [System design](docs/architecture/HLD.md) · [API specification](docs/architecture/API_SPEC.md) · [Data model](docs/architecture/DATABASE_SCHEMA.md) |
| **Track decisions** | [Threat model](docs/architecture/THREAT_MODEL.md) · [Architecture decisions](docs/architecture/ADR/index.md) · [Roadmap](docs/architecture/IMPLEMENTATION_PLAN.md) |

<details>
<summary><strong>Open the interactive project showcase locally</strong></summary>

Open <code>docs/index.html</code> in your browser. Select a path in the network explorer to see how management requests, VPN traffic, and metrics move through the system.

<img src="docs/assets/readme/showcase.png" alt="OpenMesh project landing page with a dark network diagram and controls for three network paths" width="100%">

</details>

## License

Apache License 2.0. WireGuard runs as an external system service under its own license.
