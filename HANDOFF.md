# HANDOFF — mvel

## Last Session

Completed Task 7 of Batch 5 (#534 test TCK reorganization). Absorbed ~290 adapted compat/mvel3 test methods from 10 source classes into 5 TCK target classes, then deleted the originals. 1469 TCK tests pass, 0 failures, 2 pre-existing errors (ImportTest FQCN), 257 skipped (INTERPRETED mode limitations).

Source classes deleted: PropertyAccessAdaptedTest (66), ControlFlowAdaptedTest (52), CoreMethodResolutionAdaptedTest (50), InlineCollectionsAdaptedTest (39), CoreCollectionsAndMapsAdaptedTest (32), ArraysAdaptedTest (18), VarargAdaptedTest (5), TrailingBlanksAdaptedTest (3), ScopeAdaptedTest (2), CollectionElementByIndexAdaptedTest (1).

Target growth: PropertyAccessTest (+66 → 165 total), ControlFlowTest (+55 → 194 total), CollectionTest (+90 → 214 total), MethodInvocationTest (+55 → 113 total).

## Immediate Next Step

Resume from Task 8 of Batch 5. Run `work continue` and follow `docs/plans/2026-12-06-test-tck-reorg.md`.

Remaining work:
- **Task 8:** Absorb remaining adapted tests (~210 tests from 18 files)
- **Batch 6:** Handle compat/mvel2 remnants → `tck.compat` for limbo features
- **Batch 7:** Reorganize non-behaviour test packages (internal, parser, lambda)
- **Batch 8:** Final verification + cleanup (includes dedup of helper methods)

Task 8 sources (18 files): CoreOperatorsAdaptedTest (34) → OperatorTest, CoreTypeCoercionAdaptedTest (32) → TypeCoercionTest, TypesAndInferenceAdaptedTest (44) → TypeCoercionTest + PropertyAccessTest, CoreImportsAdaptedTest (34) → ImportTest, CoreStringAdaptedTest (17) → StringTest, FunctionsAdaptedTest (17) → FunctionTest (new), WithAdaptedTest (23) → MutationBlockTest, MutationsAdaptedTest (19) → PropertyAccessTest, CommentParsingAdaptedTest (21) → StringTest or new ParsingTest, RegularExpressionAdaptedTest (10) → RegexTest (new), ProjectionsAdaptedTest (19) → CollectionTest/LambdaTest, CoreMiscAdaptedTest (25) → distribute, CoreRegressionAdaptedTest (19) → distribute, FailureAdaptedTest (15) → distribute, MvelCompileExpNullSafeAdaptedTest (5) → PropertyAccessTest, I18nAdaptedTest (1) → StringTest, StringConcatWithHashAdaptedTest (2) → StringTest, StaticMethodImportAdaptedTest (1) → ImportTest.

## Key Decisions

- TCK categories: Arithmetic, String, Collection, ControlFlow, Operator, PropertyAccess, MethodInvocation, TypeCoercion, Assignment, Lambda, Import, MutationBlock, CastAndConversion + API
- `empty`/`isdef` tests → `tck.compat/` as `@Disabled` (living feature-gap documentation)
- compat/mvel2 and compat/mvel3 adapted are 1:1 pairs (both by Toshiya, same PRs #460-#470) — adapted versions are primary, mvel2 originals serve as reference only
- No tests deleted during reorg — dedup later with 100% overlap confirmation
- 2 pre-existing errors in `ImportTest` (FQCN resolution in COMPILED mode) — not a regression
- Tests using POJO inner classes must be in `public` test classes when outside `org.mvel3` package
- Tests passing immutable collections as vars need `new ArrayList<>(List.of(...))` wrapper
- INTERPRETED mode skips use `assumeTrue(mode != ExecutionMode.INTERPRETED, "specific reason")` — 257 skips documented across 1469 tests
- PDFFieldUtil kept as compat import in ControlFlowTest — utility class with no MVEL3 equivalent
- CollectionTest made `public` for inner class accessibility
- MethodInvocationTest: `primitiveSubtyping` and `staticMethodInvocation` @Disabled (pre-existing unresolved symbols)

## Key Gotchas for Next Session

1. **Helper method duplication** — `createTestMap()`, `createBaseVars()`, `createControlFlowVars()`, `getTypesTestImports()`, `executeExpression()`, `evalCF()`, `assertEvalCF()` duplicated across TCK classes. Address in Batch 8 cleanup.
2. **PojoContextTest.pojoEvaluatorInputs** pre-existing failure — same-type pojo declarations cause `__context` method signature collision. Not a regression.
3. **Conversion pattern for Task 8** — same as Tasks 6-7: strip `test` prefix, `@Test` → `@ParameterizedTest @EnumSource`, replace helper calls with `mode.eval()` or `assertEval()`. Tests with POJO property access or block expressions may need INTERPRETED skip.
4. **Accessibility trap** — ArithmeticTest, TypeCoercionTest, CollectionTest already made `public` for inner class access. Any new TCK class with inner POJO types needs the same.
5. **Parallel forks work well** — Task 7 used 4 parallel forks (one per target TCK class) successfully. Same approach recommended for Task 8.
6. **IDE tools required** — hook blocks Edit/Write on source files; use IntelliJ MCP tools (ide_insert_member, ide_replace_text_in_file). Multi-method content in a single ide_insert_member call works.
7. **Import optimization gotcha** — ide_insert_member with `reformat: true` (default) strips imports that aren't yet referenced. Add imports AFTER all method insertions, or set `reformat: false`.

## References

- `docs/plans/2026-12-06-test-tck-reorg.md` — implementation plan (8 batches, 11 tasks)
- `docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md` — design spec
- `.plan` — queue (#534 active)
- Branch: `wip/test-tck-reorg`, issue: mvel/mvel#534

## Previous Sessions

### Session 15 (this session)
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
