# Local development

## Prerequisites

- JDK 21 and Git
- Docker with the Compose plugin and a running Docker engine
- Bash, such as Git Bash on Windows
- OpenSSL if you use the example command to generate a local JWT secret

The Maven wrapper in `backend/` downloads Maven on first use.

## Configure and start the services

Run from the repository root.

```bash
test -f backend/.env || cp backend/.env.example backend/.env
test -f infrastructure/.env || cp infrastructure/.env.example infrastructure/.env
openssl rand -hex 32
```

Put the generated value in `JWT_SECRET` in `backend/.env`. Keep the database settings in both files in sync. If you change `SERVER_PORT`, set `BACKEND_PORT` to the same value in `infrastructure/.env`.

```bash
bash scripts/infrastructure/render.sh
docker compose --project-directory infrastructure up -d
docker compose --project-directory infrastructure ps
```

The renderer writes `infrastructure/generated/prometheus.yml`. Run it again and recreate the Prometheus container after changing the backend scrape port.

## Run the control plane

```bash
cd backend
set -a
. ./.env
set +a
bash ./mvnw spring-boot:run
```

| Service | Default address |
| --- | --- |
| Swagger UI | [localhost:8081/swagger-ui.html](http://localhost:8081/swagger-ui.html) |
| Actuator health | [localhost:8081/actuator/health](http://localhost:8081/actuator/health) |
| PostgreSQL | `localhost:5433` |
| Redis | `localhost:6379` |
| Prometheus | [localhost:9090](http://localhost:9090) |
| Grafana | [localhost:3000](http://localhost:3000) |

Grafana credentials are set in `infrastructure/.env`. The infrastructure example supplies local development defaults.

## Run the tests

From `backend/`, run `bash ./mvnw verify`. The integration tests start PostgreSQL and Redis using Testcontainers, which needs a working Docker engine.

Open `docs/index.html` from the repository root to preview the project showcase. The [dashboard](../../frontend/README.md) and [Linux agent](../../vpn-agent/README.md) are documented on the roadmap.
