# ADR-008: Backend build structure

**Status:** Accepted (draft) — 2026-08-16

## Context

The master plan demands layered architecture without giant services. Options:
multi-module Maven vs single module with enforced package layering.

## Decision

**Single Maven module** (`backend/`) with hexagonal package structure
(`api / application / domain / infrastructure`) enforced by **ArchUnit**
in CI:

- `domain` depends on nothing external (pure Java).
- `application` depends on `domain` + ports.
- `api` depends on `application` (DTO mapping at boundary).
- `infrastructure` implements ports.
- No class may import across layers except through ports.

## Alternatives considered

- Multi-module Maven: better compile-time isolation, but adds reactor
  complexity, slower iteration, IDE overhead — not justified at this size.
- Package-by-feature only: lacks layer enforcement the prompt requires.

## Consequences

- Fast builds, simple IDE import, one artifact to deploy.
- Architecture rules are executable (ArchUnit test fails CI on violations).