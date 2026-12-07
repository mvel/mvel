# HANDOFF — mvel

## Last Session

Completed #580 (importable operator functions). Specced #581 (triage remaining skipped tests).

**What landed on branch `issue-580-importable-operators`:**
1. **Created `org.mvel3.operators` package** — `Soundex` (package-private, Knuth's algorithm ported
   from MVEL2) and `Operators` (public utility class with 4 static methods).
2. **Enabled 14 previously disabled tests** — 5 soundex, 1 similarity, 1 convertableTo, 6 isdef,
   1 ternaryIsdef. All use function-call syntax (`Operators.soundslike("Robert", "Rupert")`).
3. **Review fix** — empty-string division-by-zero in `strsim` (NaN → 1.0f), added positive
   widening test for `convertableTo`.

**Specced on branch `issue-581-triage-skipped-tests` (stacked on #580):**
1. Reconciled issue's 45 claim → actual count is 36 disabled tests.
2. Full spec at `docs/specs/issue-581-triage-skipped-tests/2026-12-07-triage-skipped-tests-design.md`.
3. Triaged 16 known limitations: 3 fix-now, 2 move to Mvel2UnportedTest, 11 defer as separate issues.

## Immediate Next Step

**Invoke writing-plans** for #581, then execute. Six categories:

| Category | Count | Action |
|----------|-------|--------|
| Mechanical moves | 7 | Move to Mvel2UnportedTest (5+2) or DrlCatchAllTest (1) |
| Relabel blocked | 4 | Update @Disabled with `blocked-by:#505` |
| Bug fixes | 7 | 3 null-relational NPE, 3 foreach NPE, 1 static method override |
| `with` edge cases | 3 | Need test code AND implementation |
| Limitation fixes | 3 | instanceCheckStringNotInteger, nestedEnumFromJar, bigDecimalVariableCoercion |
| File deferred issues | 11 | Create GitHub issues for each deferred limitation |

## Key Gotchas for Next Session

1. **Hook blocks Edit/Write** on source files; use IntelliJ MCP tools (may need reconnecting).
2. **`testListCreationLiteral`** in Antlr4AdditionalMVELTranspilerTest is a **pre-existing** failure — not caused by any changes.
3. **Blog entry** at `docs/blog/2026-12-07-mdp08-tck-fixes-and-operator-pipeline.md` revised with #580/#581 sections — not yet published.
4. **#580 is done but not landed** — sitting on its branch, waiting for `work end`.

## Key Decisions

- Operators implemented as importable static methods NOW; DRL infix syntax deferred to #505
- `strsim` returns `float` (0.0–1.0 ratio), not boolean
- `isdef` takes explicit map parameter — no transpiler magic
- `convertableTo` uses `isInstance` + JLS 5.1.2 widening primitives — no MVEL2 converter registry
- 11 of 16 known limitations deferred as separate issues (cross-repo, grammar, or fundamental changes)

## References

- Spec: `docs/specs/issue-581-triage-skipped-tests/2026-12-07-triage-skipped-tests-design.md`
- Diary: `docs/blog/2026-12-07-mdp08-tck-fixes-and-operator-pipeline.md`
- Issues: #580 (done), #581 (active), #505 (pluggable infix operators)

## Previous Sessions

### Session 21 (this session)
#580 importable operator functions — completed. Created org.mvel3.operators package (Soundex + Operators), enabled 14 tests, review fix for strsim NaN. #581 triage — specced, 36 tests categorized (not 45), 16 limitations triaged. Next: writing-plans → execute #581.

### Session 20
Completed #575 (TCK skip sweep, 7 of 14 fixed) and #579 (operator pipeline proving ground, 16 end-to-end tests). Filed #582 for deeper TCK issues.

### Session 19
#576 JavaCC parser removal. Deleted 10,430 lines of JavaCC infrastructure. Created DrlCatchAllTest (53 disabled reference tests). Fixed mixed int/double arithmetic bug in CoerceRewriter (9 ArithmeticTest fixes). Filed #580 (operator implementations) and #581 (fix 45 remaining skips). 2585 tests, 0 failures, 126 skipped.

### Session 18
TCK parity sweep. Filed 7 new issues (#567-#574). Completed all 12 (#563-#574): 3 code fixes (void return, lambda NPE, implicit variables), 9 stale skip removals. 197→170 test skips. Post-session: filed #575-#579, scheduled queue for JavaCC deletion → relabel → fix TCK → port operators.

### Session 17
#534 Batches 6-8. Deleted entire compat/ directory (-16,758 lines). All 11 TCK reorg tasks complete.

### Session 16
#534 Batch 5 Task 8. Absorbed remaining compat/mvel3 adapted tests. 1878 TCK tests green.
