# ADR-006: Smart Connect scoring

**Status:** Accepted (draft) — 2026-08-16

## Context

Smart Connect must pick the best server deterministically and testably, with
weights that operators can tune.

## Decision

Selection is a **pure function** `select(candidates, criteria, weights)`:

1. Filter: `ONLINE`, country match (user preference; none = any), capacity
   headroom.
2. Score per candidate: `score = Σᵢ wᵢ · subscoreᵢ`, subscores normalized
   0–100 per metric via configurable ideal/max bounds; missing/stale data
   (> 5 min) → subscore 0 (with fresh data penalty in UI).
3. Deterministic tie-break: lexicographic server ID.
4. Returns ordered candidates; primary + fallbacks.

Default weights (configurable in `application.yml`):

```yaml
latency: 35  packetLoss: 20  jitter: 15  serverLoad: 15  bandwidth: 15
```

## Consequences

- Fully unit-testable (fixture metrics → expected ordering).
- Same inputs → same output across instances (multi-instance later safe).
- Tuning is config, not code.