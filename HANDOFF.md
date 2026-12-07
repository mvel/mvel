# HANDOFF — mvel

## Last Session

TCK parity sweep. Completed 12 issues (#563-#574), filed 7 more (#575-#579, plus #577 units).

**Three code fixes landed on main:**
1. **Void return handling** (`MVELCompiler.fixVoidReturns`) — void expressions get `expr; return null;`
2. **Lambda body type resolution NPE** (`MVELToJavaRewriter`) — broadened catch for javaparser NPE
3. **Implicit variable creation** (`processAssignExpr`) — undeclared `y = expr` becomes `var y = expr`

**Test skips: 197 → 170 (27 fewer)**

## Immediate Next Step

Queue has 4 items in order:

| # | Issue | What | Scale |
|---|---|---|---|
| 1 | #576 | Delete JavaCC parser, move ~55 tests to DrlCatchAllTest | M |
| 2 | #578 | Relabel all @Disabled as never/future, audit 11 non-TCK skips | XS |
| 3 | #575 | Fix remaining 14 TCK skips (collection literals, with-block, type resolution, etc.) | M |
| 4 | #579 | Port temporal/in/matches operator tests to pluggable imports | S |

After all four: every skipped test has a clear "never" label, a "future" label with tracking issue, or is green.

## Key Decisions

- JavaCC parser (`DrlxParser`, `JavaParserMvelParser`) is dead code — delete it (#576)
- MvelParserTest tests split into: delete (bindings, already-covered), move to DrlCatchAllTest (future features)
- @Disabled tests get "never:" or "future:" prefix convention (#578)
- Temporal operators: phase 1 uses longs, units (#577) come later
- `5l + 10p` unit-aware quantities tracked in #577 — needs runtime library consideration
- OOPath planned for MVEL3 (#545)
- `modify` kept as reference — with-block + action hook, needs design
- Field bindings (`$toy : expr`) — DRL-only, delete

## Key Gotchas for Next Session

1. **Post-increment bug** — `{ int y = x++; y + x; }` returns 10 not 11 in COMPILED mode. Pre-existing.
2. **Nested list literals** — `[[1,2],[3,4]]` parse error in COMPILED mode.
3. **Hook blocks Edit/Write** on source files; use IntelliJ MCP tools.
4. **Pre-existing failures** — BigDecimal DECIMAL128 (ArithmeticTest). Not from this work.

## References

- Diary: `docs/blog/2026-12-07-mdp06-tck-parity-sweep.md`
- Issues: #575 (fixable TCK), #576 (JavaCC triage), #577 (units), #578 (relabel), #579 (port operators)
- OOPath: #545

## Previous Sessions

### Session 18 (this session)
TCK parity sweep. Filed 7 new issues (#567-#574). Completed all 12 (#563-#574): 3 code fixes (void return, lambda NPE, implicit variables), 9 stale skip removals. 197→170 test skips. Post-session: filed #575-#579, scheduled queue for JavaCC deletion → relabel → fix TCK → port operators.

### Session 17
#534 Batches 6-8. Deleted entire compat/ directory (-16,758 lines). All 11 TCK reorg tasks complete.

### Session 16
#534 Batch 5 Task 8. Absorbed remaining compat/mvel3 adapted tests. 1878 TCK tests green.
