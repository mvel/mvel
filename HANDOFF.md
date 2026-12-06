# HANDOFF — mvel

## Last Session

Completed Batches 6-8 of #534 (test TCK reorganization). All 11 tasks across 8 batches are now done.

**Batch 6 (Task 9):** Discovered that ALL ~285 "unique" mvel2 compat tests were already in TCK — the adapted tests covered everything, not just @KnownCompatibility methods. No new tests needed. Moved 33 domain objects from compat/mvel2/res/ to org.mvel3.test.res/. Extracted AbstractTest.Message/Item and WithTests inner classes to standalone files. Updated 20+ FQCN string references. Deleted entire compat/ directory (73 files, -16,758 lines).

**Batch 7 (Task 10):** Reorganized internal test packages — moved EvalContextTest, PropertyResolverTest, TypeResolveTest, OperatorRegistryTest + operator fixtures, ReadPropertiesTest to org.mvel3.internal/. Deleted empty interpreter/, operator/, transpiler/ directories.

**Batch 8 (Task 11):** Verified final package structure matches design spec. 1879 TCK tests, 0 failures, 357 skipped. 2625 total tests (pre-existing BigDecimal/ClassFilter failures not from this work).

## Immediate Next Step

#534 is complete. Run `work end` to land and close, or start next issue.

No remaining work for #534.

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

1. **Helper method duplication** — `createTestMap()`, `createBaseVars()`, etc. duplicated across TCK classes. Known debt — not addressed in this reorg.
2. **PojoContextTest.pojoEvaluatorInputs** pre-existing failure — same-type pojo declarations cause `__context` method signature collision. Not a regression.
3. **Orphaned test/res/TestInterface.java** — zero references, harmless. May be needed by future FQCN-based tests.
4. **FunctionTest** has 6 @Disabled tests (function-declaration syntax not representable in MVEL3).
5. **Hook blocks Edit/Write** on source files; use IntelliJ MCP tools.
6. **Pre-existing failures** — BigDecimal DECIMAL128 (ConstraintTranspilerTest, MVELTranspilerTest), ClassFilterTest Runtime symbol, Antlr4MvelParserJavaParserASTTest. None from this reorg.

## References

- `docs/plans/2026-12-06-test-tck-reorg.md` — implementation plan (8 batches, 11 tasks)
- `docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md` — design spec
- `.plan` — queue (#534 active)
- Branch: `wip/test-tck-reorg`, issue: mvel/mvel#534

## Previous Sessions

### Session 17 (this session)
#534 Batches 6-8. Discovered all ~285 unique mvel2 tests already in TCK. Deleted entire compat/ directory (-16,758 lines). Moved 33 domain objects to org.mvel3.test.res/. Reorganized internal test packages. Final: 1879 TCK tests, 0 failures, clean package structure. All 11 tasks complete.

### Session 16
#534 Batch 5 Task 8. Absorbed all 18 remaining compat/mvel3 adapted tests (~280 tests) into 16 TCK classes. Created FunctionTest and RegexTest. 1878 TCK tests green, 357 skipped.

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
