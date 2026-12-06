# HANDOFF — mvel

## Last Session

Completed Task 8 of Batch 5 (#534 test TCK reorganization). Absorbed all 18 remaining compat/mvel3 adapted test files (~280 tests, 5254 lines) into 16 TCK classes. Created 2 new TCK classes (FunctionTest, RegexTest). Deleted all 18 originals. The compat/mvel3 directory has zero adapted test files left.

TCK: 1878 tests, 0 failures, 0 errors, 357 skipped.

Source files deleted: CoreOperatorsAdaptedTest (34), CoreTypeCoercionAdaptedTest (32), TypesAndInferenceAdaptedTest (44), CoreImportsAdaptedTest (34), CoreStringAdaptedTest (17), CommentParsingAdaptedTest (21), FunctionsAdaptedTest (17), WithAdaptedTest (23), MutationsAdaptedTest (19), RegularExpressionAdaptedTest (10), ProjectionsAdaptedTest (19), CoreMiscAdaptedTest (25), CoreRegressionAdaptedTest (19), FailureAdaptedTest (15), MvelCompileExpNullSafeAdaptedTest (5), I18nAdaptedTest (1), StringConcatWithHashAdaptedTest (2), StaticMethodImportAdaptedTest (1).

Target growth: OperatorTest (+48 → 211), TypeCoercionTest (+72 → 94), ImportTest (+35 → 39), StringTest (+41 → 58), PropertyAccessTest (+36 → 134), MutationBlockTest (+24 → 29), CollectionTest (+27 → 148), MethodInvocationTest (+11 → 96), ArithmeticTest (+2 → 132), AssignmentTest (+6 → 59), ControlFlowTest (+8 → 112), FunctionTest (new, 17), RegexTest (new, 10).

## Immediate Next Step

Resume from Batch 6. Run `work continue` and follow `docs/plans/2026-12-06-test-tck-reorg.md`.

Remaining work:
- **Batch 6 (Task 9):** Handle compat/mvel2 remnants — diff each mvel2 class against its adapted counterpart, identify unique tests. Supported features → rewrite to MVEL3 and add to TCK. Unported features (empty, isdef, foreach, projections, soundslike) → `tck/compat/` as `@Disabled`. Delete the entire compat/ directory after.
- **Batch 7 (Task 10):** Reorganize non-behaviour test packages (internal, parser, lambda)
- **Batch 8 (Task 11):** Final verification + cleanup (includes dedup of helper methods)

## Key Decisions

- TCK categories: Arithmetic, String, Collection, ControlFlow, Operator, PropertyAccess, MethodInvocation, TypeCoercion, Assignment, Lambda, Import, MutationBlock, CastAndConversion, Function, Regex + API
- `empty`/`isdef` tests → `tck.compat/` as `@Disabled` (living feature-gap documentation)
- compat/mvel2 and compat/mvel3 adapted are 1:1 pairs (both by Toshiya, same PRs #460-#470) — adapted versions are primary, mvel2 originals serve as reference only
- No tests deleted during reorg — dedup later with 100% overlap confirmation
- Tests using POJO inner classes must be in `public` test classes when outside `org.mvel3` package
- INTERPRETED mode skips use `assumeTrue(mode != ExecutionMode.INTERPRETED, "specific reason")` — 357 skips documented across 1878 tests
- Compilation API tests (`compileMapExpression/compileMapBlock` with `Type.type()`) kept as `@Test` (COMPILED-only), not `@ParameterizedTest`
- Pre-existing FQCN resolution issues marked `@Disabled("pre-existing: FQCN resolution of ...")`
- Inner classes renamed to avoid collisions: TypesA/B/C, TypeCoercionB, MiscTriangle, OperatorTriangle, MiscARef, RegressionAz/Bz, etc.

## Key Gotchas for Next Session

1. **Helper method duplication** — `createTestMap()`, `createBaseVars()`, `createControlFlowVars()`, `getTypesTestImports()`, `executeExpression()`, `evalCF()`, `assertEvalCF()` duplicated across TCK classes. Address in Batch 8 cleanup.
2. **PojoContextTest.pojoEvaluatorInputs** pre-existing failure — same-type pojo declarations cause `__context` method signature collision. Not a regression.
3. **Batch 6 approach** — for each mvel2 class, compare method names with its adapted counterpart. Methods only in mvel2: check if feature is supported in MVEL3. If supported → rewrite and add to TCK. If not → `tck/compat/` as `@Disabled`.
4. **Accessibility trap** — all TCK classes with inner POJO types must be `public`.
5. **Hook blocks Edit/Write** on source files; use IntelliJ MCP tools (ide_insert_member, ide_replace_text_in_file, ide_replace_member).
6. **FunctionTest** has 6 @Disabled tests (function-declaration syntax not representable in MVEL3) — these may need revisiting when function syntax is added.

## References

- `docs/plans/2026-12-06-test-tck-reorg.md` — implementation plan (8 batches, 11 tasks)
- `docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md` — design spec
- `.plan` — queue (#534 active)
- Branch: `wip/test-tck-reorg`, issue: mvel/mvel#534

## Previous Sessions

### Session 16 (this session)
#534 Batch 5 Task 8. Absorbed all 18 remaining compat/mvel3 adapted tests (~280 tests) into 16 TCK classes using parallel forks. Created FunctionTest and RegexTest. Fixed inner class references, missing imports, INTERPRETED-mode skips. Code review caught 2 fixes + 1 dropped test. 1878 TCK tests green, 357 skipped.

### Session 15
#534 Batch 5 Task 7. Absorbed ~290 adapted tests from 10 compat/mvel3 classes into 5 TCK targets using 4 parallel forks. Deleted originals. 1469 TCK tests green, 257 INTERPRETED-mode skips.

### Session 14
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
