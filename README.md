# OpenMesh VPN

Open-source VPN management platform: Java/Spring Boot control plane,
WireGuard data plane, React dashboard.

## Repository layout

```text
backend/          Spring Boot 3.5 (Java 21) control plane
frontend/         React + TypeScript dashboard (Phase 6)
vpn-agent/        Linux VPN server agent (Phase 5)
infrastructure/   Docker Compose: Postgres, Redis, Prometheus, Grafana, Nginx
docs/             architecture, API, security, deployment, operations
scripts/          provisioning and helper scripts
```

## Documentation

- [High-level design](docs/architecture/HLD.md)
- [Low-level design](docs/architecture/LLD.md)
- [Threat model](docs/architecture/THREAT_MODEL.md)
- [Database schema](docs/architecture/DATABASE_SCHEMA.md)
- [API specification](docs/architecture/API_SPEC.md)
- [Implementation plan](docs/architecture/IMPLEMENTATION_PLAN.md)
- [Local development](docs/deployment/LOCAL.md)
- [VPN server deployment](docs/deployment/VPN_SERVER.md)

## Getting started (quick)

```powershell
copy .env.example .env                 # root
cp infrastructure/.env.example infrastructure/.env

cd infrastructure
docker compose up -d

cd ..\backend
# needs JDK 21 + Maven (see docs/deployment/LOCAL.md)
.\mvnw spring-boot:run
```

- API: http://localhost:8081/api/v1 (Swagger at /swagger-ui.html)
- Grafana: http://localhost:3000 (admin/admin)
- Prometheus: http://localhost:9090

## Status

Phase 1 (project foundation) in progress. See docs/architecture/IMPLEMENTATION_PLAN.md.

## License

Apache License 2.0. WireGuard is GPL-2.0 but runs as an external system
service and is not linked into this project's code.