# Work Notes — mvel/mvel#535

## 2026-12-06 — Session 1: Close INTERPRETED mode gaps

### What was done

Implemented all 10 planned tasks across 4 batches:

1. **Block parsing (#544)** — Extended `mvelStart` grammar with `blockStatement+ EOF`. Removed 102 block-related skips; 65 tests now pass, 37 re-tagged to actual root causes.
2. **Import resolution (#543)** — Added wildcard import resolution to `EvalContext.resolveClass`. 15 tests pass; 8 re-tagged (need .class literals, inner class resolution).
3. **Easy operators** — Shift ops (#536, 6 tests), power op (#537, 8 tests), escape sequences (#538, 4 tests), array .length + 2D (#539, 5 tests).
4. **Medium gaps** — Cast annotation `#type#` (#540, 5 tests), static method resolution with numeric widening (#541, 5 tests), null-arg dispatch (#542, 5 tests).

**Result:** 356 → 238 TCK skips. 118 tests unlocked. 87.3% dual-mode parity.

### Code review findings

- Fixed: unicode escape error handling (try-catch for malformed hex)
- Fixed: misleading skip message on `arrayCreation2d`
- Noted (not fixed): `coerceArgs` doesn't handle boxed Number params, `castTo` duplicates `visitCastExpression` logic

### What remains for the epic

The remaining 238 skips include COMPILED-only skips and deeper INTERPRETED gaps:
- Function definitions (~18 tests) — needs function registry
- Projections (~18 tests) — needs projection visitor
- Map-to-POJO cast coercion — deeper MVEL semantic
- .class literals, inner classes, nested enums — deeper type resolution
- Indexed assignment (`foo[0] = value`) — assignment target resolution
- Block scope isolation — child `EvalContext` for block scopes

### Child issue status

| Issue | Status | Notes |
|-------|--------|-------|
| #536 | Closable | All shift tests pass |
| #537 | Closable | All power tests pass |
| #538 | Closable | All escape tests pass |
| #539 | Mostly done | .length and 2D creation work; indexed assignment and 2D index access remain |
| #540 | Closable | Cast annotation works |
| #541 | Mostly done | Math.sin/ceil/abs work; chained static→instance dispatch remains |
| #542 | Mostly done | Null args and nested methods work; Map-to-POJO cast coercion remains |
| #543 | Mostly done | Wildcard imports work; .class literals, inner classes remain |
| #544 | Mostly done | Grammar fix works; scope isolation and some re-tagged tests remain |
