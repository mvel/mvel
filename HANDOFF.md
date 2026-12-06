# HANDOFF — mvel

## Last Session

Completed Task 6 of Batch 5 (#534 test TCK reorganization). Absorbed ~330 adapted compat/mvel3 test methods from 10 source classes into 6 TCK target classes, then deleted the originals. 719 TCK tests pass, 0 failures, 0 errors, 102 skipped (INTERPRETED mode limitations).

Source classes deleted: ArithmeticAdaptedTest (123), ComparisonAdaptedTest (69), CompoundAssignmentOperatorAdaptedTest (19), LiteralParsingAdaptedTest (17), LiteralBooleanPrecedenceAdaptedTest (12), CompileArithmeticIdentifierAdaptedTest (10), RelationalComparisonAdaptedTest (6), EqualityComparisonAdaptedTest (3), TernaryOpPriorityAdaptedTest (2), PrimitiveTypesAdaptedTest (2).

Target growth: OperatorTest (+170 → 257 total), ArithmeticTest (+120 → 233 total), AssignmentTest (+35 → 66 total), TypeCoercionTest (+3 → 33), StringTest (+6 → 31), MutationBlockTest (+1 → 9).

Key discovery: INTERPRETED mode covers only ~86% of TCK test surface. Gaps: power operator (`**`), shift operators, block expressions with `var`/`return`, cast annotations (`#double#`), string escape sequences, some static method resolution patterns. Each gap documented with `assumeTrue` and a specific skip reason.

## Immediate Next Step

Resume from Task 7 of Batch 5. Run `work continue` and follow `docs/plans/2026-12-06-test-tck-reorg.md`.

Remaining work:
- **Task 7:** Absorb property access, control flow, collections adapted tests (~290 tests)
- **Task 8:** Absorb remaining adapted tests (operators, types, strings, functions, misc, ~210 tests)
- **Batch 6:** Handle compat/mvel2 remnants → `tck.compat` for limbo features
- **Batch 7:** Reorganize non-behaviour test packages (internal, parser, lambda)
- **Batch 8:** Final verification + cleanup (includes dedup of helper methods)

Task 7 sources: PropertyAccessAdaptedTest (66), ControlFlowAdaptedTest (52), CoreMethodResolutionAdaptedTest (50), InlineCollectionsAdaptedTest (39), CoreCollectionsAndMapsAdaptedTest (32), ArraysAdaptedTest (18), VarargAdaptedTest (5), TrailingBlanksAdaptedTest (3), ScopeAdaptedTest (2), CollectionElementByIndexAdaptedTest (1).

## Key Decisions

- TCK categories: Arithmetic, String, Collection, ControlFlow, Operator, PropertyAccess, MethodInvocation, TypeCoercion, Assignment, Lambda, Import, MutationBlock, CastAndConversion + API
- `empty`/`isdef` tests → `tck.compat/` as `@Disabled` (living feature-gap documentation)
- compat/mvel2 and compat/mvel3 adapted are 1:1 pairs (both by Toshiya, same PRs #460-#470) — adapted versions are primary, mvel2 originals serve as reference only
- No tests deleted during reorg — dedup later with 100% overlap confirmation
- 2 pre-existing errors in `ImportTest` (FQCN resolution in COMPILED mode) — not a regression
- Tests using POJO inner classes must be in `public` test classes when outside `org.mvel3` package
- Tests passing immutable collections as vars need `new ArrayList<>(List.of(...))` wrapper
- INTERPRETED mode skips use `assumeTrue(mode != ExecutionMode.INTERPRETED, "specific reason")` — 102 skips documented across 719 tests

## Key Gotchas for Next Session

1. **Helper method duplication** — `createTestMap()`, `createComparisonTestMap()`, `getTypesTestImports()`, `executeExpression()` duplicated across TCK classes. Address in Batch 8 cleanup.
2. **PojoContextTest.pojoEvaluatorInputs** pre-existing failure — same-type pojo declarations cause `__context` method signature collision. Not a regression.
3. **Conversion pattern for Task 7/8** — same as Task 6: strip `test` prefix, `@Test` → `@ParameterizedTest @EnumSource`, replace helper calls with `mode.eval()` or `assertEval()`. Tests with POJO property access or block expressions may need INTERPRETED skip.
4. **ComparisonAdaptedTest tests used POJO access** — stayed as `@Test` (not dual-mode). Task 7's PropertyAccessAdaptedTest will face the same pattern.
5. **Accessibility trap** — ArithmeticTest and TypeCoercionTest already made `public` for inner class access. Any new TCK class with inner POJO types needs the same.

## References

- `docs/plans/2026-12-06-test-tck-reorg.md` — implementation plan (8 batches, 11 tasks)
- `docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md` — design spec
- `.plan` — queue (#534 active)
- Branch: `wip/test-tck-reorg`, issue: mvel/mvel#534

## Previous Sessions

### Session 14 (this session)
#534 Batch 5 Task 6. Absorbed ~330 adapted tests from 10 compat/mvel3 classes into 6 TCK targets. Deleted originals. 719 TCK tests green. Discovered INTERPRETED mode covers 86% of test surface.

### Session 13
#534 Batch 4. Migrated MVELCompilerTest (30 tests) + TypesAndInferenceTest (72 tests). Created MapContextTest, ListContextTest, PojoContextTest, ExpressionAnalyzerTest. Moved 4 standalone classes. Discovered accessibility trap + ImmutableCollections quirk.

### Session 12
#534 test TCK reorganization. Full audit of 141 test files. Design spec + implementation plan. Batches 1-3 complete: infrastructure + Mvel3InterpreterTest → 14 TCK categories. 464 dual-mode tests passing.

### Session 11
#533 printer decoupling. Deleted extension visit methods from fork's DPPV (463 lines). Cleaned ConcreteSyntaxModel stubs. Added visitExtensionNode to MVELPrintVisitor.

### Session 10
Batch 3 of #532. Moved generators to mvel3-generators module. Closed #529, #530.

### Session 9
#529/#530/#532 combined. MetaModelRegistry. Three-module restructure.

### Session 8
#531 extension generator pipeline.

### Session 7
#528 move extension visitors.

### Session 6
#527 visitExtensionNode cascade.
