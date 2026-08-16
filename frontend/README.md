# frontend/

OpenMesh VPN dashboard — React 19 + TypeScript + Vite.

Planned for Phase 6 of the implementation plan. See
[IMPLEMENTATION_PLAN.md](../docs/architecture/IMPLEMENTATION_PLAN.md).

## Structure (planned)

```text
src/
├── api/        typed API client
├── auth/       token store + refresh handling
├── components/ UI primitives
├── features/   dashboard, servers, devices, connect, diagnostics, privacy,
│               usage, settings, admin
├── pages/      routed pages
└── lib/        wg config parsing, QR generation
```

## Quickstart (once scaffolded)

```bash
npm ci
npm run dev    # http://localhost:5173 (proxied to the backend)
```