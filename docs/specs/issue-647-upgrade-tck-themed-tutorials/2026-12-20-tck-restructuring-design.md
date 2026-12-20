# TCK Restructuring Design — Issue #647

## Problem

The TCK has ~1,040 tests across 30 classes accumulated organically over time. Test names
are opaque (`mathN`, `jiraNNN`, `mvelNNN`, `shouldFailN`), tests are scattered across
wrong classes (comment parsing in StringTest, boolean logic in ControlFlowTest), helper
classes are duplicated across 6+ files, and several user-facing features have no TCK
coverage at all.

The suite should read as if it was designed from the start: every class has a clear
organizing principle, consistent naming, logical progression, and no misplaced tests.

## Scope

- Restructure all 30 TCK test classes (23 mvel3-core, 7 mvel3-imperfect)
- Promote 6 non-TCK test classes (~104 tests) into the TCK
- Rename all opaque test names to descriptive names
- Move all misplaced tests to their correct class
- Consolidate duplicate helper classes into shared fixtures
- Migrate 3 imperfect TCK classes to DualModeTest
- Fill identified coverage gaps
- Zero test coverage loss

## Out of scope

- Internal implementation tests (~750 tests) stay where they are
- Transpiler output verification tests (MVELTranspilerTest etc.) — not TCK
- Parser infrastructure tests — not TCK
- Performance testing
- Feature flag interaction testing

## Design

### Two organizing principles

Every TCK class follows one of two patterns:

**Category A — Structured permutation.** Systematic coverage of a feature's
input space. Tests are grouped by dimension (operator × type, cast direction,
escape sequence type) into comment-delimited sections. Names are descriptive but
functional (`intPlusDoubleWidensToDouble`). No story needed — the structure
is the documentation.

**Category B — Coherent themed.** A real-world domain scenario that
progressively demonstrates a feature. Test names describe scenarios
(`summerAfternoon_fullyHot`). Sections build from basics to advanced.
FuzzyTest (climate control) and TraitTest (veterinary clinic) are the
exemplars.

Category assignment happens after cleanup for borderline classes — once
misplaced tests are relocated, the remaining tests reveal whether the class
has thematic coherence (B) or is a permutation matrix (A).

### Pre-step: shared test fixtures

Before any restructuring, extract duplicated helpers into a shared location:

| Helper | Currently in | Action |
|---|---|---|
| `createTestMap()` | ArithmeticTest, AssignmentTest, ControlFlowTest, MutationBlockTest, OperatorTest, PropertyAccessTest | Extract to `TestFixtures.createTestMap()` |
| `EchoContext` | MethodInvocationTest, TypeCoercionTest | Extract to `test.res.EchoContext` |
| `Triangle` | CollectionTest, ImportTest, MethodInvocationTest | Extract to `test.res.Triangle` |
| `ScriptHelper228`, `Person228` | MethodInvocationTest, TypeCoercionTest | Extract to `test.res` |
| `AGenericTestClass` | MethodInvocationTest, TypeCoercionTest | Extract to `test.res` |
| `PersonAddresses`, `Address` | PropertyAccessTest, TypeCoercionTest | Extract to `test.res` |

### Category A — Structured permutation

| Class | Tests | Grouping | Work |
|---|---|---|---|
| **ArithmeticTest** | ~90 | literals, unary, binary (by op), precedence, BigDecimal, type promotion | Rename `mathN`/`jiraNNN` to descriptive names. Organize into comment-delimited sections |
| **AssignmentTest** | ~40 | simple, compound (`+=` through `^=`), increment/decrement, destructuring | Organize into sections. Add missing `%=`, `&=`, `\|=`, `^=` |
| **CastAndConversionTest** | 7→40+ | widening (each pair), narrowing, autoboxing, String casts, array element | Expand. Currently only int↔double |
| **TypeCoercionTest** | ~70 | numeric promotion rules, BigDecimal/BigInteger, null handling, collection coercion | Relocate misplaced tests from legacy grab-bag to correct classes. Deduplicate with ArithmeticTest |
| **RegexTest** | 10→20 | match operator, negation, combined boolean, pattern reuse | Rename `regExpOK`/`mvel231`. Absorb misplaced regex from OperatorTest |
| **ImportTest** | ~30 | FQN, package, static, wildcard, nested class, enum | Minor cleanup. Already decent |
| **StringTest** | 45→37 | literals, concatenation, escapes (octal/unicode/special), i18n | Move 8 misplaced comment-parsing tests → CommentTest |

### Category B — Coherent themed

| Class | Tests | Work |
|---|---|---|
| **CollectionTest → ListTest, MapTest, ArrayTest** | ~100 | Split by collection type. Move `forEach` to ControlFlowTest. Each split class gets a theme |
| **ControlFlowTest** | ~80 | Move misplaced boolean/operator tests → ComparisonTest. Good DualMode structure stays |
| **LambdaTest** | ~35 | Minor naming polish. Already well-organized |
| **OperatorTest → ComparisonTest, BitwiseTest, PluggableOperatorTest** | ~180 | Major split. Boolean logic + equality + relational → ComparisonTest (Category A). Bitwise → BitwiseTest (Category A). Pluggable ops (contains, strsim, temporal, matches, in, startsWith, endsWith) → PluggableOperatorTest (Category B, themed) |
| **MutationBlockTest** | ~35 | Rename `with2`/`inlineWith3a`. Good DualMode section stays |
| **TraitTest** | ~40 | No changes. Exemplary |
| **IterableTest** | ~23 | No changes. Exemplary (library catalog theme) |
| **RangeTest** | ~35+12 | Merge RangeIntegrationTest. Already partially themed (inventory, schedule, crew) |
| **RatioTest** | ~7 | No changes. Clean and focused |

**Deferred categorization** (clean first, categorize after):

| Class | Tests | Decision point |
|---|---|---|
| **PropertyAccessTest** | ~100→80 | After moving 20+ misplaced tests to their correct classes, assess: if remaining tests form a coherent domain (POJO/Map/List navigation with null-safe chains), theme it. If it's a permutation matrix of access patterns, make it Category A |
| **MethodInvocationTest** | ~90 | After consolidating 40+ inner classes, assess: if tests form a coherent domain (dispatch resolution), theme it. If it's just method-call permutations, Category A |

### New TCK classes (Category C)

| New class | Source | Tests | Category |
|---|---|---|---|
| **TupleTest** | TupleIntegrationTest + InterpreterTupleTest | 24 | Decide after reviewing: themed or permutation |
| **ClassFilterTest** | api/ClassFilterTest | 22 | B (security sandboxing scenarios) |
| **OOPathTest** | InterpreterOOPathTest | 12 | B (deep navigation scenarios). Needs dual-mode |
| **ReifiedTypeTest** | units/ReifiedTypeTCKTest | 8 | A (type system permutation). Already DualModeTest — just move |
| **CommentTest** | misplaced from StringTest | 8 | A (comment syntax permutation) |
| **SimilarityTest** | internal/SimilarityOpsTest | 31 | B (text matching scenarios) |

### Imperfect module TCK fixes (Category D)

| Class | Work |
|---|---|
| **BayesOperatorTest** (20) | Migrate to DualModeTest. Remove manual compiled/interpreted pairs |
| **DempsterShaferTest** (20) | Migrate to DualModeTest. Absorb MassFunctionHashTagTest (3 tests) |
| **ShadowCompanionTest** (18) | Migrate to DualModeTest. Move misplaced compound assignment tests → AssignmentTest |
| **ImperfectReasoningTest** (10) | Rename to scenario-driven names. Already DualModeTest |
| **FuzzyTest** (18) | Absorb InterpreterFuzzyHashTagTest (10 tests). Already exemplary |

### Existing well-organized classes (no changes)

- CrossPathConsistencyTest — clean parameterized meta-test
- DrlCatchAllTest — intentional inventory of unimplemented DRL features
- Mvel2UnportedTest — intentional inventory of unported MVEL2 features
- WeightedFuzzyOperatorTest — small, focused
- BayesInferenceIntegrationTest — well-themed (hospital diagnostics)
- EpistemicStateTest — well-themed (emergency triage)

### Test directory cleanup

The `tck/` package currently contains non-test classes that break the
"everything in tck/ is a test" principle:

| Path | Contents | Action |
|---|---|---|
| `tck/operators/` | 10 operator implementation fixtures (AfterOperator, BeforeOperator, ContainsOperator, etc.) | Move to `test.res.operators` — these are test fixtures, not TCK tests |

Additionally, shared test domain objects are scattered across the root
test package (`org.mvel3.Foo`, `org.mvel3.Bar`, `org.mvel3.Base`, etc.)
and duplicated in `org.mvel3.test.res`. The pre-step helper consolidation
should also inventory and deduplicate these domain objects.

### Relationship to prior spec

The `test-tck-reorg` spec (2026-12-06) designed the original TCK
architecture: extracting DualModeTest, creating the `tck/` package,
absorbing compat tests. That work is complete. This spec is the sequel
— upgrading the classes that work created into a coherent, well-organized
test suite.

### Cross-cutting rules

**Renaming opaque tests.** When a test named `jiraNNN` or `mvelNNN` is renamed,
add a one-line `// Regression: #NNN` comment if the test exists specifically
because of a reported bug. This is the one case where a comment adds value —
the "why this specific test exists" is non-obvious. Tests that happen to have
JIRA names but test general features get renamed without a comment.

**Misplaced test relocation.** 10 categories of misplaced tests:

| What | From | To |
|---|---|---|
| Comment parsing (8 tests) | StringTest | CommentTest (new) |
| Boolean logic/precedence | ControlFlowTest | ComparisonTest (from OperatorTest split) |
| forEach loops | CollectionTest | ControlFlowTest |
| Property mutation | AssignmentTest, TypeCoercionTest | PropertyAccessTest |
| String operations | PropertyAccessTest | StringTest |
| Object instantiation | PropertyAccessTest | MethodInvocationTest |
| Increment/decrement | PropertyAccessTest | AssignmentTest |
| Regex patterns | OperatorTest | RegexTest |
| Contains/isEmpty | OperatorTest | CollectionTest or PluggableOperatorTest |
| Compound assignment | ShadowCompanionTest | AssignmentTest |

**DualModeTest enforcement.** Every TCK test class must implement DualModeTest
and use `@ParameterizedTest @EnumSource(ExecutionMode.class)`. Classes that
currently use manual compiled/interpreted pairs must be migrated.

**No test coverage loss.** Every test that moves must preserve its assertion.
Before and after each phase: run `mvn test` across all modules. Count test
methods per class before and after — totals must match (plus any new gap-filling
tests).

## Execution phases

### Phase 1 — Foundation (low risk)

1. Extract shared test fixtures
2. Split OperatorTest → ComparisonTest, BitwiseTest, PluggableOperatorTest
3. Create new TCK classes (TupleTest, ClassFilterTest, OOPathTest, ReifiedTypeTest, CommentTest, SimilarityTest)
4. Merge RangeIntegrationTest into RangeTest
5. Rename all Category A test classes (ArithmeticTest, AssignmentTest, CastAndConversionTest, TypeCoercionTest, RegexTest, ImportTest, StringTest)
6. Merge to main

### Phase 2 — Themed classes (higher risk)

1. Clean PropertyAccessTest and MethodInvocationTest — move misplaced tests to correct classes, consolidate helpers, then decide A or B
2. Split CollectionTest → ListTest, MapTest, ArrayTest
3. Clean ControlFlowTest — move misplaced boolean tests → ComparisonTest
4. Rename MutationBlockTest legacy names
5. Move all remaining misplaced tests per the relocation table
6. Add themes to Category B classes that need them
7. Merge to main

### Phase 3 — Imperfect module

1. Migrate BayesOperatorTest, DempsterShaferTest, ShadowCompanionTest to DualModeTest
2. Absorb MassFunctionHashTagTest into DempsterShaferTest
3. Absorb InterpreterFuzzyHashTagTest into FuzzyTest
4. Rename ImperfectReasoningTest to scenario names
5. Merge to main

### Phase 4 — Coverage gaps (can overlap with other phases)

1. Expand CastAndConversionTest (7→40+ tests)
2. Add missing compound assignments to AssignmentTest
3. Add gap-filling tests identified during restructuring
4. Final audit: verify every feature has TCK coverage

## Verification

After each phase:
- `mvn clean test` passes across all modules
- Test method count matches or exceeds pre-restructuring count
- No test class has tests that belong in a different class
- Every test name describes what it verifies

## References

- FuzzyTest.java — exemplar themed test (climate control)
- TraitTest.java — exemplar themed test (veterinary clinic)
- IterableTest.java — exemplar themed test (library catalog)
- GitHub issue #647
- GitHub issue #610 (FuzzyTest as first themed example)
