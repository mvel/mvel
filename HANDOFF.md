# HANDOFF — mvel

## Last Session

Completed Batch 4 of #534 test TCK reorganization. Migrated MVELCompilerTest (30 tests) into MapContextTest, ListContextTest, PojoContextTest (API), plus MethodInvocationTest and OperatorTest (TCK). Migrated TypesAndInferenceTest (72 tests) across 9 TCK/API classes. Created ExpressionAnalyzerTest for the 16 `ExpressionAnalyzer` API tests. Moved 4 standalone test classes to target packages (MVELExceptionHierarchyTest, ClassFilterTest, MVELPersistenceTest → `api/`; CrossPathConsistencyTest → `tck/`).

Discovered accessibility trap: package-private test classes with `public static` inner classes used as POJO contexts fail when moved to a different package — the generated evaluator code can't access the inner classes. Fix: make the enclosing test class `public`. Hit on both PojoContextTest and MVELPersistenceTest.

Also discovered `List.of()` returns `ImmutableCollections.List12` (package-private), which breaks MVEL's type inference in compiled mode. Fix: use `new ArrayList<>(List.of(...))`.

## Immediate Next Step

Resume from Batch 5 of the plan. Run `work continue` and follow `docs/plans/2026-12-06-test-tck-reorg.md`.

Remaining batches:
- **Batch 5:** Absorb compat/mvel3 adapted tests (~830 tests) → TCK (3 tasks)
- **Batch 6:** Handle compat/mvel2 remnants → `tck.compat` for limbo features
- **Batch 7:** Reorganize non-behaviour test packages (internal, parser, lambda)
- **Batch 8:** Final verification + cleanup

Batch 5 is the largest remaining batch. Each adapted test class follows the same conversion pattern: strip `test` prefix, replace `executeExpression()` with `assertEval()`, add `@ParameterizedTest @EnumSource(ExecutionMode.class)`, delete the adapted source class. Task 6 (arithmetic/comparison/assignment, ~330 tests), Task 7 (property/control/collections, ~290 tests), Task 8 (remaining ~210 tests).

## Key Decisions

- TCK categories: Arithmetic, String, Collection, ControlFlow, Operator, PropertyAccess, MethodInvocation, TypeCoercion, Assignment, Lambda, Import, MutationBlock, CastAndConversion + API
- `empty`/`isdef` tests → `tck.compat/` as `@Disabled` (living feature-gap documentation)
- compat/mvel2 and compat/mvel3 adapted are 1:1 pairs (both by Toshiya, same PRs #460-#470) — adapted versions are primary, mvel2 originals serve as reference only
- No tests deleted during reorg — dedup later with 100% overlap confirmation
- 2 pre-existing errors in `ImportTest` (FQCN resolution in COMPILED mode) — not a regression
- 3 intentional duplicate removals from TypesAndInferenceTest (testTypeCoercion2, testJIRA151d, testJIRA165b)
- Tests using POJO inner classes must be in `public` test classes when outside `org.mvel3` package
- Tests passing immutable collections as vars need `new ArrayList<>(List.of(...))` wrapper

## Key Gotchas for Next Session

1. **Helper method duplication** — `getTypesTestImports()`, `executeExpression()`, `createTestMap()` are duplicated across 8 TCK classes. Code review flagged as Note — address in Batch 8 cleanup.
2. **PojoContextTest.pojoEvaluatorInputs** pre-existing failure — same-type pojo declarations cause `__context` method signature collision in generated code. Not a regression.
3. **compat adapted tests** use `executeExpressionWithDefaultVariables()` and `createTestMap()` extensively — the conversion to TCK needs to inline or replicate these helpers.

## References

- `docs/plans/2026-12-06-test-tck-reorg.md` — implementation plan (8 batches, 11 tasks)
- `docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md` — design spec
- `.plan` — queue (#534 active)
- Branch: `wip/test-tck-reorg`, issue: mvel/mvel#534

## Previous Sessions

### Session 13 (this session)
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
