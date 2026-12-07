# HANDOFF — mvel

## Last Session

Completed #576: JavaCC parser removal and MvelParserTest triage.

**What landed:**
1. **Deleted JavaCC infrastructure** — DrlxParser, JavaParserMvelParser, StaticMvelParser,
   ParseStart, TokenTypes, JavaTokenHelper, mvel.jj grammar (6,520 lines), all javacc-support
   classes, ph-javacc-maven-plugin. Net: 10,430 lines deleted.
2. **Moved Provider/StringProvider/StreamProvider** from generated to source (Antlr4MvelParser needs them).
3. **Simplified MvelParser.Factory** — removed USE_ANTLR toggle from factory and 31 test files.
4. **Created DrlCatchAllTest** — 53 disabled reference tests (temporal operators, in/matches/str[op],
   OOPath, HalfBinaryExpr, modify, with).
5. **Fixed mixed int/double arithmetic** — CoerceRewriter was narrowing Double→int via
   .intValue() in arithmetic expressions, causing integer division. Fix: skip coercion when
   both sides are standard numeric types; let Java handle promotion. Fixed 9 ArithmeticTest failures.

**Test results:** 2585 run, 0 failures, 126 skipped.

## Immediate Next Step

Queue has 2 items:

| # | Issue | What | Scale |
|---|---|---|---|
| 1 | #580 | Implement importable operator functions (soundslike, strsim, isdef, convertable_to) | M |
| 2 | #581 | Fix all 45 remaining skipped tests: 11 bugs, 19 limitations, 8 moves, 3 with edges, 4 kept for #580 | L |

After both: every skipped test outside DrlCatchAllTest and Mvel2UnportedTest is either green or has
a clear tracking issue.

## Key Decisions

- Operators (soundslike, isdef, strsim, convertable_to) implemented as importable static methods NOW,
  DRL infix syntax (`a soundslike b`) deferred to #505
- `with` edge cases (variable capture, leading-dot, nested in map) are gaps in existing working
  implementation, not DRL features — fix them
- Void method as expression — detect void return, substitute null in transpiler
- All 19 "known limitations" scheduled as fixes, not just relabels
- Antlr4MvelParserTest temporal operator tests kept — will work after #580

## Key Gotchas for Next Session

1. **Hook blocks Edit/Write** on source files; use IntelliJ MCP tools.
2. **Post-increment bug** — `{ int y = x++; y + x; }` returns 10 not 11 in COMPILED mode.
3. **Nested list literals** — `[[1,2],[3,4]]` parse error in COMPILED mode.
4. **foreach transpilation NPE** — 3 tests in MVELTranspilerTest.

## References

- Diary: `docs/blog/2026-12-07-mdp07-javacc-removal.md`
- Issues: #580 (operator functions), #581 (fix remaining skips)
- Prior queue (completed): #576 (JavaCC triage)
- OOPath: #545, Pluggable infix operators: #505

## Previous Sessions

### Session 19 (this session)
#576 JavaCC parser removal. Deleted 10,430 lines of JavaCC infrastructure. Created DrlCatchAllTest (53 disabled reference tests). Fixed mixed int/double arithmetic bug in CoerceRewriter (9 ArithmeticTest fixes). Filed #580 (operator implementations) and #581 (fix 45 remaining skips). 2585 tests, 0 failures, 126 skipped.

### Session 18
TCK parity sweep. Filed 7 new issues (#567-#574). Completed all 12 (#563-#574): 3 code fixes (void return, lambda NPE, implicit variables), 9 stale skip removals. 197→170 test skips. Post-session: filed #575-#579, scheduled queue for JavaCC deletion → relabel → fix TCK → port operators.

### Session 17
#534 Batches 6-8. Deleted entire compat/ directory (-16,758 lines). All 11 TCK reorg tasks complete.

### Session 16
#534 Batch 5 Task 8. Absorbed remaining compat/mvel3 adapted tests. 1878 TCK tests green.
