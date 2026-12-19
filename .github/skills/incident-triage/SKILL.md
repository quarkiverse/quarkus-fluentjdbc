---
name: incident-triage
description: >
  Use this skill for production-like bug triage and unclear regressions. Apply a structured flow to reproduce, isolate, reduce, identify root cause, and prepare a minimal safe fix plan.
---

## Goal

Turn vague failures into evidence-based root cause quickly.

## Triage flow

1. Reproduce the issue (or tighten failure signals if repro is partial).
2. Isolate failing layer:
   - auth/filter chain
   - REST/controller contract
   - service/business logic
   - query/datasource path
   - external client integration
3. Reduce to the smallest failing scenario.
4. Identify root cause with concrete evidence.
5. Define minimal, behavior-safe fix scope.
6. Define regression guard (targeted test/assertion).

## Rules

- Prefer evidence over theory.
- Avoid broad refactors during incident fix.
- Keep rollback-safe changes when urgency is high.

