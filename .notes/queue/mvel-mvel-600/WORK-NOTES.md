# Work Notes — mvel/mvel#600

## Session 2026-12-08

### Completed

- Re-enabled 3 `Antlr4MvelParserTest` dot-free infix tests (`testDotFreeExpr`,
  `testDotFreeEnclosed`, `testDotFreeEnclosedWithNameExpr`). Grammar already
  supported the syntax via the `InfixOperatorExpression` rule at line 131 of
  `Mvel3Parser.g4`. Tests were stale — blocked on #505 which was completed.
- Relabeled `TypeResolveTest.testHalfBinaryExpr` as `future:drl` — HalfBinaryExpr
  (`value > 1 && < 5`) may not be feasible without introducing grammar ambiguity.
- Migrated 4 temporal operator tests in `DrlCatchAllTest` from bracket syntax
  (`after[5s,*]`) to parenthesized syntax (`after(5s)`). Re-labeled as
  `blocked-by:#577`.
- Updated `CLAUDE.md` — removed stale limitations for custom operators and
  power operator (both work).
- Queued #577 (unit-aware quantities) and updated the issue body with blocked
  tests list and TCK revision note.

### Status

Done. Full suite green: 2671 tests, 0 failures, 79 skipped (-3 from session).

### Next

#577 — unit-aware quantities. Pluggable unit conversion for temporal literals
as operator arguments.
