# OpenMesh VPN — Local Development (Windows)

| Field | Value |
|---|---|
| Document version | 1.0 (2026-08-16) |

## 1. Prerequisites (verified on the reference machine)

| Tool | Required | Reference machine | Status |
|---|---|---|---|
| OS | Windows 10/11 | Windows | OK |
| JDK | 21 (LTS) | 11.0.30 | **MISSING — install Temurin 21** |
| Maven | via `./mvnw` wrapper | not installed | wrapper bundled (no install needed) |
| Node.js | ≥ 20 | v24.14.0 | OK |
| npm | ≥ 10 | 11.9.0 | OK |
| Docker Desktop | ≥ 24 | 29.7.2 | **installed, daemon not running — start it** |
| Git | ≥ 2.40 | 2.54.0 | OK |

Java install (one of):

```powershell
winget install EclipseAdoptium.Temurin.21.JDK
# verify
java -version   # must report 21
```

## 2. Start infrastructure (Docker Compose)

```powershell
cd infrastructure
copy .env.example .env      # fill placeholder passwords
docker compose up -d
docker compose ps           # postgres, redis, prometheus, grafana, nginx
```

| Service | URL | Port |
|---|---|---|
| PostgreSQL | localhost | 5433* |
| Redis | localhost | 6379 |
| Prometheus | http://localhost:9090 | 9090 |
| Grafana | http://localhost:3000 (admin/admin, change it) | 3000 |

*On workstations with a native PostgreSQL or Apache on 5432/8080, the stack
runs on 5433 / backend 8081. Defaults are set in `.env` (see `.env.example`).
Render Prometheus' scrape config first:

```bash
bash scripts/render-infra.sh   # generates infrastructure/generated/prometheus.yml
docker compose up -d
```

## 3. Backend

```powershell
cd backend
copy .env.example .env
set -a; source ../.env 2>/dev/null   # or set vars in your shell / IDE run config
./mvnw spring-boot:run                # or: ./mvnw -DskipTests package && java -jar target/*.jar
```

- API: http://localhost:8080/api/v1
- Swagger UI (dev profile): http://localhost:8080/swagger-ui.html
- Actuator health: http://localhost:8080/actuator/health

## 4. Frontend

```powershell
cd frontend
npm ci
npm run dev        # http://localhost:5173, proxied to :8080
```

## 5. Tests

```powershell
cd backend
./mvnw verify              # unit + integration (Testcontainers) + ArchUnit
cd ../frontend
npm run lint && npm test
```

## 6. Common issues

- **Docker not running**: start Docker Desktop, wait for the engine, retry.
- **Port 5432 in use**: change the host port mapping in `docker-compose.yml`.
- **`mvnw` not executable/JAVA_HOME**: ensure JDK 21 is the active java
  (`java -version`) and `JAVA_HOME` points to the Temurin 21 install.
- **CORS errors**: dev Vite proxy handles same-origin; do not call :8080
  directly from the browser unless the CORS allowlist includes :5173.