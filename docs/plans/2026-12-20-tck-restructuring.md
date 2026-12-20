# TCK Restructuring Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use executing-plans to
> implement this plan task-by-task. Use ide-tooling for ALL code
> navigation, moves, renames, and structural editing. No bash grep/find
> on Java files. No subagents — inline execution only.

**Spec:** `docs/specs/issue-647-upgrade-tck-themed-tutorials/2026-12-20-tck-restructuring-design.md`
**Focal issue:** #647 — upgrade TCK tests to themed tutorials with real-world scenarios
**Issue group:** #647

**Goal:** Restructure the entire TCK test suite (~1,040 tests across 30 classes) so it reads as a coherently designed reference — well-organized, well-named, no misplaced tests.

**Architecture:** This is a pure restructuring — no new production code. Tests are moved between classes, renamed, organized into sections, and promoted from non-TCK packages. Verification at each step is `mvn test` passing with preserved test counts. All file operations use IntelliJ refactoring tools to maintain import correctness.

**Tech Stack:** JUnit 5, AssertJ, DualModeTest interface, IntelliJ MCP refactoring tools

## Global Constraints

- **Zero test coverage loss.** Every moved test preserves its assertion. Test counts must match or exceed pre-restructuring counts.
- **DualModeTest enforced.** Every TCK class implements `DualModeTest` and uses `@ParameterizedTest @EnumSource(ExecutionMode.class)`.
- **IntelliJ tools only.** Use `ide_move_file` for file moves, `ide_refactor_rename` for renames, `ide_refactor_safe_delete` for deletions. No bash file operations on Java sources.
- **Naming convention.** Opaque names (`mathN`, `jiraNNN`, `mvelNNN`, `shouldFailN`) become descriptive. Regression-specific tests get `// Regression: #NNN` comment.
- **Section convention.** Classes use comment-delimited sections matching the exemplar pattern (FuzzyTest, TraitTest). Example: `// --- Literals ---`
- **Commit after every task.** Each task ends with a verified commit.

---

## Batch 1: Foundation — shared fixtures and structural splits

After this batch: shared helpers are deduplicated, operator fixtures moved out of `tck/`, OperatorTest split into 3 focused classes, 6 new TCK classes exist. All tests pass.

### Task 1: Extract shared test fixtures and move operator fixtures

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/test/res/TestFixtures.java`
- Modify: ArithmeticTest, AssignmentTest, ControlFlowTest, MutationBlockTest, OperatorTest, PropertyAccessTest (remove inline `createTestMap()`)
- Modify: MethodInvocationTest, TypeCoercionTest (remove inline `EchoContext`, `ScriptHelper228`, `Person228`, `AGenericTestClass`)
- Modify: CollectionTest, ImportTest, MethodInvocationTest (remove inline `Triangle`)
- Modify: PropertyAccessTest, TypeCoercionTest (remove inline `PersonAddresses`, `Address`)
- Move: `tck/operators/*.java` (10 files) → `test/res/operators/` (use `ide_move_file`)

**Interfaces:**
- Produces: `TestFixtures.createTestMap()` — static method returning `Map<String, Object>` with standard test data
- Produces: `test.res.EchoContext`, `test.res.Triangle`, `test.res.PersonAddresses` etc. — shared fixture classes

- [ ] **Step 1: Baseline test count**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`
Record the total test count. This is the baseline — every subsequent step must match or exceed it.

- [ ] **Step 2: Identify all duplicate helpers**

Use `ide_search_text` to find each duplicated helper:
- Query: `createTestMap` — find all classes containing this method
- Query: `class EchoContext` — find all definitions
- Query: `class Triangle` — find all definitions
- Query: `class PersonAddresses` — find all definitions

For each, note the canonical version (the most complete one) and which classes have copies.

- [ ] **Step 3: Create TestFixtures class**

Create `mvel3-core/src/test/java/org/mvel3/test/res/TestFixtures.java` with the canonical `createTestMap()` as a static method. Use the version from ArithmeticTest as the canonical source.

- [ ] **Step 4: Move duplicate helper classes to test.res**

For each duplicated class (EchoContext, Triangle, PersonAddresses, Address, Person228, ScriptHelper228, AGenericTestClass):
- Use `ide_move_file` to move the canonical version to `org.mvel3.test.res`
- Delete the duplicate copies from other test classes (remove the inner class definitions)
- Use `ide_find_references` to verify all usages now resolve to the shared version

- [ ] **Step 5: Update all test classes to use shared fixtures**

In each test class that had `createTestMap()`:
- Replace the local `createTestMap()` method body with a delegation to `TestFixtures.createTestMap()`
- Or remove the local method and update call sites to `TestFixtures.createTestMap()`

- [ ] **Step 6: Move operator fixtures out of tck/**

Use `ide_move_file` to move each file in `mvel3-core/src/test/java/org/mvel3/tck/operators/` to `mvel3-core/src/test/java/org/mvel3/test/res/operators/`:
- AfterOperator, AfterTemporalOperator, BeforeOperator, ContainsOperator, EndsWithOperator, IncludesOperator, MatchesOperator, StartsWithOperator, StrLengthOperator, StrOperator

IntelliJ will update all import statements in OperatorTest automatically.

- [ ] **Step 7: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`
Verify test count matches baseline.

Commit: `refactor(test): extract shared test fixtures and move operator classes out of tck/ Refs #647`

---

### Task 2: Split OperatorTest into ComparisonTest, BitwiseTest, PluggableOperatorTest

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/tck/ComparisonTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/BitwiseTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/PluggableOperatorTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java` (delete after split)

**Interfaces:**
- Produces: ComparisonTest — boolean literals, equality, relational, logical operators, instanceof, precedence, null handling
- Produces: BitwiseTest — AND, OR, XOR, NOT, shifts
- Produces: PluggableOperatorTest — contains, strsim, temporal, matches, in, startsWith, endsWith, strLength

- [ ] **Step 1: Read OperatorTest and classify every test method**

Use `ide_file_structure` on OperatorTest to get all method names. Read the file in sections. Classify each test into one of:
- **Comparison** — boolean literals, equality (`==`, `!=`), relational (`<`, `>`, `<=`, `>=`), logical (`&&`, `||`, `!`), instanceof, precedence, null comparisons, ternary boolean expressions
- **Bitwise** — `&`, `|`, `^`, `~`, `<<`, `>>`, `>>>`
- **Pluggable** — contains, strsim/soundex/similarity, temporal (after/before), matches/regex, in, startsWith, endsWith, strLength, chor (null-coalescing goes here too)

Write the classification down before moving anything.

- [ ] **Step 2: Create ComparisonTest**

Create the class implementing `DualModeTest`. Copy all Comparison-classified tests from OperatorTest. Organize into sections:
```
// --- Boolean literals ---
// --- Equality (== and !=) ---
// --- Relational (<, >, <=, >=) ---
// --- Logical (&&, ||, !) ---
// --- Short-circuit evaluation ---
// --- instanceof ---
// --- Precedence ---
// --- Null handling ---
```

- [ ] **Step 3: Create BitwiseTest**

Create the class implementing `DualModeTest`. Copy all Bitwise-classified tests. Organize into sections:
```
// --- Bitwise AND, OR, XOR ---
// --- Bitwise NOT ---
// --- Shift operators (<<, >>, >>>) ---
```

- [ ] **Step 4: Create PluggableOperatorTest**

Create the class implementing `DualModeTest`. Copy all Pluggable-classified tests. Organize into sections:
```
// --- contains / not contains ---
// --- String similarity (strsim, soundex) ---
// --- Temporal operators (after, before) ---
// --- matches (regex) ---
// --- in operator ---
// --- startsWith / endsWith ---
// --- strLength ---
// --- Null-coalescing (chor) ---
```

- [ ] **Step 5: Rename opaque tests in all three new classes**

Rename `jiraNNN`, `mvelNNN`, `shouldFailN`, `booleanModeOnlyN`, `randomExpressionN` to descriptive names. Examples:
- `jira152` → describe what the expression tests
- `shouldFail2` → `invalidOperatorOnNullThrows`
- `booleanModeOnly4` → describe the boolean scenario
- `randomExpression1` → describe the expression being tested

Add `// Regression: #NNN` for tests that exist because of a specific bug.

- [ ] **Step 6: Delete OperatorTest**

Use `ide_refactor_safe_delete` on OperatorTest.java. All its tests now live in the three new classes.

- [ ] **Step 7: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`
Verify total test count equals OperatorTest's original count (the three new classes combined).

Commit: `refactor(test): split OperatorTest into ComparisonTest, BitwiseTest, PluggableOperatorTest Refs #647`

---

### Task 3: Create new TCK classes from promoted non-TCK tests

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/tck/TupleTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/CommentTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/ClassFilterTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/OOPathTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/SimilarityTest.java`
- Move: `mvel3-core/src/test/java/org/mvel3/units/ReifiedTypeTCKTest.java` → `mvel3-core/src/test/java/org/mvel3/tck/ReifiedTypeTest.java`

**Interfaces:**
- Produces: TupleTest — dual-mode tests for tuple creation, destructuring, component access, nested tuples
- Produces: CommentTest — dual-mode tests for comment parsing (line, block, nested)
- Produces: ReifiedTypeTest — already DualModeTest, just package move
- Produces: ClassFilterTest — dual-mode tests for class filtering/sandboxing
- Produces: OOPathTest — dual-mode tests for deep property navigation
- Produces: SimilarityTest — dual-mode tests for string similarity operators

- [ ] **Step 1: Create TupleTest in tck package**

Read `TupleIntegrationTest.java` and `InterpreterTupleTest.java`. Create `tck/TupleTest.java` implementing `DualModeTest` with all tests converted to the `@ParameterizedTest @EnumSource(ExecutionMode.class)` pattern. Organize into sections:
```
// --- Tuple creation ---
// --- Component access ---
// --- Destructuring ---
// --- Nested tuples ---
// --- Assignment ---
```

- [ ] **Step 2: Create CommentTest in tck package**

Read StringTest and identify the 8 comment-parsing tests (`okQuoteComment`, `ifComment`, `forEachQuoteCommentBug`, etc.). Create `tck/CommentTest.java` implementing `DualModeTest`. Move these tests there. Organize into sections:
```
// --- Line comments ---
// --- Block comments ---
// --- Comments in expressions ---
```

Remove these tests from StringTest.

- [ ] **Step 3: Move ReifiedTypeTCKTest to tck package**

Use `ide_move_file` to move `units/ReifiedTypeTCKTest.java` to `tck/ReifiedTypeTest.java`. Use `ide_refactor_rename` to rename the class from `ReifiedTypeTCKTest` to `ReifiedTypeTest`. IntelliJ updates imports automatically.

- [ ] **Step 4: Create ClassFilterTest in tck package**

Read `api/ClassFilterTest.java` (22 tests). Create `tck/ClassFilterTest.java` implementing `DualModeTest`. Convert tests to the parameterized pattern. The source class tests allowlist/blocklist filtering — organize into sections:
```
// --- Allowlist filtering ---
// --- Blocklist filtering ---
// --- Combined filters ---
// --- Error cases ---
```

- [ ] **Step 5: Create OOPathTest in tck package**

Read `interpreter/InterpreterOOPathTest.java` (12 tests). Create `tck/OOPathTest.java` implementing `DualModeTest`. Convert interpreter-only tests to dual-mode. Organize:
```
// --- Simple deep traversal ---
// --- Collection filtering ---
// --- Optional/null-safe paths ---
// --- Chained OOPath expressions ---
```

- [ ] **Step 6: Create SimilarityTest in tck package**

Read `internal/SimilarityOpsTest.java` (31 tests). These are pure Java API tests — convert the string similarity operator tests to MVEL expression-level tests using `DualModeTest`. Organize:
```
// --- Levenshtein distance ---
// --- Jaro-Winkler similarity ---
// --- Soundex matching ---
// --- Similarity threshold ---
```

- [ ] **Step 7: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`
Verify: new tests appear in test count, no decrease from previous baseline.

Commit: `refactor(test): create TupleTest, CommentTest, move ReifiedTypeTest to tck Refs #647`

---

## Batch 2: Relocations and Category A restructuring

After this batch: all misplaced tests are in their correct class, all Category A classes have descriptive names and section structure, RangeIntegrationTest is merged. All tests pass.

### Task 4: Relocate all misplaced tests

This is the critical dependency-ordering task. Tests must be moved to their target class before either source or target is restructured.

**Files:**
- Modify: ControlFlowTest (move boolean tests OUT → ComparisonTest)
- Modify: CollectionTest (move forEach tests OUT → ControlFlowTest)
- Modify: StringTest (comment tests already moved in Task 3)
- Modify: PropertyAccessTest (move tests OUT → StringTest, MethodInvocationTest, AssignmentTest)
- Modify: ComparisonTest (receive boolean tests from ControlFlowTest)
- Modify: ControlFlowTest (receive forEach tests from CollectionTest)
- Modify: RegexTest (receive regex tests from PluggableOperatorTest — `regEx`, `regExNegate`, `regExWithAnd`)
- Modify: TypeCoercionTest (move misplaced tests OUT → PropertyAccessTest for property mutation tests)

- [ ] **Step 1: Move boolean/operator tests from ControlFlowTest → ComparisonTest**

Use `ide_search_text` in ControlFlowTest to find: `andOperator`, `orOperator`, `shortPathOrTrue`, `precedenceOrder`, `multiStatement`, `shortPathNullCheck`.
Cut these test methods and their helpers. Add them to ComparisonTest in the appropriate section.

- [ ] **Step 2: Move forEach tests from CollectionTest → ControlFlowTest**

Find `forEach2`, `forEach3`, `forEach4` in CollectionTest. Move to ControlFlowTest under a `// --- Enhanced for / forEach ---` section.

- [ ] **Step 3: Move misplaced tests from PropertyAccessTest**

Read PropertyAccessTest. Identify and move:
- String tests (`strAppend`, `strAppendMixed`, `stringEscapingQuotes`, `stringEscapingApostrophe`) → StringTest
- Object instantiation tests (`objectInstantiation*`) → MethodInvocationTest
- Increment/decrement tests (`incrementOperator`, `preIncrementOperator`) → AssignmentTest
- Deep assignment tests (`deepAssignment`, `deepAssignment2`) → AssignmentTest

- [ ] **Step 4: Move regex tests from PluggableOperatorTest → RegexTest**

Find regex-related tests that landed in PluggableOperatorTest during the split (the `matches` section): `regEx`, `regExNegate`, `regExWithAnd` and similar. Move to RegexTest.

- [ ] **Step 5: Move misplaced tests from TypeCoercionTest**

Read TypeCoercionTest. Identify property mutation tests (`setCoercion`, `setCoercion2`, `fieldCoercion1`, `listCoercion`) and move to PropertyAccessTest. Move strong typing error tests to ComparisonTest or a future ErrorTest.

- [ ] **Step 6: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`
Verify total test count is unchanged (tests moved, not lost).

Commit: `refactor(test): relocate all misplaced tests to correct TCK classes Refs #647`

---

### Task 5: Restructure ArithmeticTest and AssignmentTest

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/AssignmentTest.java`

- [ ] **Step 1: Restructure ArithmeticTest**

Read every test in ArithmeticTest. Rename all `mathN` and `jiraNNN` tests to descriptive names. Add `// Regression: #NNN` where the test exists for a specific bug.

Organize into sections:
```
// --- Integer literals ---
// --- Long literals ---
// --- Float and double literals ---
// --- BigDecimal literals ---
// --- Unary operators (negation, positive) ---
// --- Addition ---
// --- Subtraction ---
// --- Multiplication ---
// --- Division ---
// --- Modulo ---
// --- Power ---
// --- Precedence ---
// --- Type promotion (int + double → double, etc.) ---
// --- BigDecimal arithmetic ---
// --- Output type verification ---
```

Naming examples:
- `math3` → `integerDivisionTruncates`
- `math44b` → describe the specific expression
- `jira208` → `bigDecimalDivisionPreservesPrecision` with `// Regression: #208`

- [ ] **Step 2: Restructure AssignmentTest**

Rename `intAddNum`, `bigDecimalSubVar`, `badParserConstruct`, `shouldFail9/10` to descriptive names.

Organize into sections:
```
// --- Simple assignment ---
// --- Compound addition (+=) ---
// --- Compound subtraction (-=) ---
// --- Compound multiplication (*=) ---
// --- Compound division (/=) ---
// --- Compound modulo (%=) ---
// --- Compound bitwise (&=, |=, ^=) ---
// --- Increment and decrement (++, --) ---
// --- Shift assignment (<<=, >>=, >>>=) ---
// --- Variable declaration (var) ---
// --- Error cases ---
```

- [ ] **Step 3: Add missing compound assignments**

Add tests for `%=`, `&=`, `|=`, `^=` following the existing pattern:
```java
@ParameterizedTest
@EnumSource(ExecutionMode.class)
void compoundModuloAssignment(ExecutionMode mode) {
    assertEval(mode, "int x = 10; x %= 3; return x;", 1);
}
```

- [ ] **Step 4: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`
Verify count matches (original + new gap-filling tests).

Commit: `refactor(test): restructure ArithmeticTest and AssignmentTest with descriptive names Refs #647`

---

### Task 6: Restructure TypeCoercionTest, RegexTest, StringTest, ImportTest, CastAndConversionTest

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/TypeCoercionTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/RegexTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/StringTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ImportTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/CastAndConversionTest.java`

- [ ] **Step 1: Restructure TypeCoercionTest**

After relocations (Task 4), rename remaining opaque tests (`jIRA93`, `jIRA100`, `mVEL228/232/234/235/236`).

Organize into sections:
```
// --- Integer promotion rules ---
// --- Floating-point promotion ---
// --- BigDecimal preservation ---
// --- BigInteger handling ---
// --- Null coercion ---
// --- Collection coercion ---
// --- Char coercion ---
// --- Class literal coercion ---
// --- Exponential notation ---
```

- [ ] **Step 2: Restructure RegexTest**

Rename `regExpOK`, `regExpPreCompiledBug`, `mvel231`, `parsingStability4`, `regExOR`.

Organize into sections:
```
// --- Basic pattern matching (~) ---
// --- Negated matching (!~) ---
// --- Regex with boolean operators ---
// --- Pattern edge cases ---
```

- [ ] **Step 3: Restructure StringTest**

Comment tests already moved out in Task 3. Rename remaining opaque names (`edson`, `randomExpression7/8`, `jira96`, `jira122/122b`, `jira183`).

Organize into sections:
```
// --- String literals ---
// --- String concatenation ---
// --- Escape sequences (backslash, octal, unicode) ---
// --- Unicode and i18n ---
// --- String with hash expressions ---
```

- [ ] **Step 4: Restructure ImportTest**

Minor cleanup — rename any opaque tests, verify section structure. Already decent.

Organize into sections:
```
// --- Fully qualified names ---
// --- Package imports ---
// --- Static imports ---
// --- Wildcard imports ---
// --- Nested/inner class imports ---
// --- Enum imports ---
// --- instanceof with imports ---
```

- [ ] **Step 5: Expand CastAndConversionTest**

Currently 7 tests (int↔double, int→String, one downcast, autoboxing). Expand to cover the type system systematically:

```java
// --- Widening (safe casts) ---
// int → long, int → float, int → double, long → float, long → double, float → double

// --- Narrowing (lossy casts) ---
// double → int, double → float, long → int, double → long

// --- Autoboxing ---
// int ↔ Integer, double ↔ Double, boolean ↔ Boolean

// --- String conversions ---
// int → String, String → int (via Integer.parseInt), boolean → String

// --- Null casts ---
// (String) null, (Integer) null

// --- Array element promotion ---
// int[] cast scenarios
```

Write ~30 new tests following the DualModeTest pattern.

- [ ] **Step 6: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`

Commit: `refactor(test): restructure Category A tests — TypeCoercion, Regex, String, Import, CastAndConversion Refs #647`

---

### Task 7: Merge RangeIntegrationTest into RangeTest

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/RangeTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/RangeIntegrationTest.java` (use `ide_refactor_safe_delete`)

- [ ] **Step 1: Read both files**

Use `ide_file_structure` on both files. Identify tests in RangeIntegrationTest that duplicate RangeTest vs. tests that add unique coverage (e.g., range in for-in loops, progression step).

- [ ] **Step 2: Merge unique tests into RangeTest**

For each non-duplicate test in RangeIntegrationTest, convert to DualModeTest pattern if not already, and add to the appropriate section in RangeTest.

- [ ] **Step 3: Delete RangeIntegrationTest**

Use `ide_refactor_safe_delete`. Verify no other classes reference it.

- [ ] **Step 4: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`

Commit: `refactor(test): merge RangeIntegrationTest into tck/RangeTest Refs #647`

---

## Batch 3: Category B restructuring — splits and themed classes

After this batch: CollectionTest split into 3 focused classes, ControlFlowTest and MutationBlockTest cleaned up, PropertyAccessTest and MethodInvocationTest cleaned and categorized. All tests pass.

### Task 8: Split CollectionTest into ListTest, MapTest, ArrayTest

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/tck/ListTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/MapTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/ArrayTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java` (use `ide_refactor_safe_delete`)

- [ ] **Step 1: Read CollectionTest and classify every test**

Use `ide_file_structure` on CollectionTest. Classify each test:
- **List** — list literals, list access, list methods, projections on lists, inline list, `[T]` array types used as lists
- **Map** — map literals, map access, map operations, inline maps
- **Array** — array creation, array access, array methods (filter/map/sort/sum), 2D arrays, sized arrays, MVEL array types

Tests that operate on generic "collections" (e.g., forEach — already moved to ControlFlowTest) or sets go to ListTest (the most general collection class).

- [ ] **Step 2: Create ListTest**

Implement `DualModeTest`. Move all List-classified tests. Rename opaque names (`mvel179`, `mvel241`). Organize into sections:
```
// --- List literals ---
// --- List access (index) ---
// --- List modification ---
// --- Inline list creation ---
// --- List projections ---
// --- Set literals ---
// --- Error cases ---
```

- [ ] **Step 3: Create MapTest**

Implement `DualModeTest`. Move all Map-classified tests. Rename opaque names. Organize:
```
// --- Map literals ---
// --- Map access (key) ---
// --- Map modification ---
// --- Inline map creation ---
// --- Nested maps ---
// --- Map iteration ---
// --- Error cases ---
```

- [ ] **Step 4: Create ArrayTest**

Implement `DualModeTest`. Move all Array-classified tests. Rename opaque names. Organize:
```
// --- Array creation ---
// --- Array access (index) ---
// --- Sized array creation ---
// --- Multi-dimensional arrays ---
// --- MVEL array types [T] ---
// --- Array collection methods (filter, map, sort, sum, etc.) ---
// --- Array coercion ---
// --- Error cases ---
```

- [ ] **Step 5: Delete CollectionTest**

Use `ide_refactor_safe_delete`.

- [ ] **Step 6: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`
Verify: ListTest + MapTest + ArrayTest test count equals original CollectionTest count (minus the forEach tests moved earlier).

Commit: `refactor(test): split CollectionTest into ListTest, MapTest, ArrayTest Refs #647`

---

### Task 9: Clean ControlFlowTest, MutationBlockTest, LambdaTest

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/MutationBlockTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/LambdaTest.java`

- [ ] **Step 1: Restructure ControlFlowTest**

Boolean tests already moved out in Task 4. forEach tests moved in. Rename opaque names (`jira115ForEachContains`, `jIRA166`, `mVEL222`, `shouldFail8/11`).

Organize into sections:
```
// --- Ternary operator ---
// --- Code blocks ---
// --- Classic for loops ---
// --- Enhanced for (for-each) ---
// --- While loops ---
// --- Do-while loops ---
// --- Switch statements ---
// --- Try-catch-finally ---
// --- Return statements ---
// --- Break and continue ---
```

- [ ] **Step 2: Restructure MutationBlockTest**

Rename `with2`, `with3`, `inlineWith3a`, etc. to descriptive names.

Organize into sections:
```
// --- Compact with { } ---
// --- modify statement ---
// --- with statement ---
// --- Dotted targets ---
// --- Nested mutation blocks ---
// --- Compound assignment in mutation blocks ---
```

- [ ] **Step 3: Polish LambdaTest**

Already well-organized. Minor naming polish only — check for any `mvelNNN` or `jiraNNN` names. Verify section structure.

- [ ] **Step 4: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`

Commit: `refactor(test): restructure ControlFlowTest, MutationBlockTest, polish LambdaTest Refs #647`

---

### Task 10: Clean PropertyAccessTest and MethodInvocationTest

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/PropertyAccessTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/MethodInvocationTest.java`

- [ ] **Step 1: Restructure PropertyAccessTest**

Misplaced tests already moved out in Task 4. Rename opaque names (`mvel308MapEntryIteration`, `mvel226NullMapTernary`).

Assess what remains: if it's a coherent domain (property navigation with null-safety), organize as Category B with sections:
```
// --- Simple variable access ---
// --- Dot-notation property access ---
// --- Nested property chains ---
// --- Null-safe navigation (?.) ---
// --- Elvis operator (?:) ---
// --- Null-assert (!.) ---
// --- Map property access ---
// --- Indexed access ---
```

If it's a permutation matrix (just all access patterns), organize as Category A with the same sections but no theme.

- [ ] **Step 2: Restructure MethodInvocationTest**

Consolidate the 40+ inner classes — move shared ones to `test.res` (some already done in Task 1). Rename opaque names (`jira103bOverloadedSetter`, `jira113StaticMethodByFqn`, `jira151MethodOnSupertype`).

Organize into sections:
```
// --- No-arg method calls ---
// --- Method calls with arguments ---
// --- Chained method calls ---
// --- Static method calls ---
// --- Constructor calls ---
// --- Overloaded methods ---
// --- Varargs ---
// --- Generic methods ---
// --- Covariant return types ---
// --- Method on supertype ---
// --- Error cases ---
```

- [ ] **Step 3: Verify and commit**

Run: `mvn test -pl mvel3-core -q 2>&1 | tail -5`

Commit: `refactor(test): restructure PropertyAccessTest and MethodInvocationTest Refs #647`

---

## Batch 4: Imperfect module

After this batch: all imperfect TCK classes use DualModeTest, hash-tag tests absorbed, ImperfectReasoningTest has scenario names. All tests pass across both modules.

### Task 11: Migrate imperfect TCK classes to DualModeTest and absorb tests

**Files:**
- Modify: `mvel3-imperfect/src/test/java/org/mvel3/tck/BayesOperatorTest.java`
- Modify: `mvel3-imperfect/src/test/java/org/mvel3/tck/DempsterShaferTest.java`
- Modify: `mvel3-imperfect/src/test/java/org/mvel3/tck/ShadowCompanionTest.java`
- Modify: `mvel3-imperfect/src/test/java/org/mvel3/tck/ImperfectReasoningTest.java`
- Modify: `mvel3-imperfect/src/test/java/org/mvel3/tck/FuzzyTest.java`
- Delete: `mvel3-imperfect/src/test/java/org/mvel3/imperfect/MassFunctionHashTagTest.java`
- Delete: `mvel3-imperfect/src/test/java/org/mvel3/imperfect/InterpreterFuzzyHashTagTest.java`

- [ ] **Step 1: Baseline imperfect test count**

Run: `mvn test -pl mvel3-imperfect -q 2>&1 | tail -5`
Record the baseline.

- [ ] **Step 2: Migrate BayesOperatorTest to DualModeTest**

Read BayesOperatorTest. Currently has manual compiled/interpreted pairs. Convert to `implements DualModeTest` with `@ParameterizedTest @EnumSource(ExecutionMode.class)`. Consolidate the manual pairs into single parameterized tests (halving the method count but preserving coverage).

- [ ] **Step 3: Migrate DempsterShaferTest to DualModeTest**

Same pattern as Step 2. Additionally, read `MassFunctionHashTagTest` (3 tests) and absorb its tests into DempsterShaferTest under a `// --- Hash-tag belief/plausibility queries ---` section. Delete MassFunctionHashTagTest.

- [ ] **Step 4: Migrate ShadowCompanionTest to DualModeTest**

Convert to DualModeTest. Move misplaced compound assignment tests (`compoundAssignment_property_*`) to AssignmentTest in mvel3-core (cross-module move — copy the test, verify it works in AssignmentTest, then remove from ShadowCompanionTest).

- [ ] **Step 5: Absorb InterpreterFuzzyHashTagTest into FuzzyTest**

Read InterpreterFuzzyHashTagTest (10 tests). Convert to DualModeTest pattern. Add to FuzzyTest under a `// --- Hash-tag membership queries ---` section. Delete InterpreterFuzzyHashTagTest.

- [ ] **Step 6: Rename ImperfectReasoningTest**

Already DualModeTest. Rename tests from feature-oriented (`probabilityAnd_jointProbability`) to scenario-oriented names matching the medical diagnosis theme in the class Javadoc.

- [ ] **Step 7: Verify and commit**

Run: `mvn test -pl mvel3-imperfect -q 2>&1 | tail -5`
Also run: `mvn test -pl mvel3-core -q 2>&1 | tail -5` (for the compound assignment tests moved to AssignmentTest)

Commit: `refactor(test): migrate imperfect TCK to DualModeTest, absorb hash-tag tests Refs #647`

---

## Final verification

After all batches:

- [ ] Run `mvn clean test` across all modules — zero failures
- [ ] Verify no test class in `tck/` has tests that belong in a different class
- [ ] Verify every test name describes what it verifies (no `mathN`, `jiraNNN`, `mvelNNN`, `shouldFailN` survive)
- [ ] Verify `tck/operators/` directory no longer exists
- [ ] Verify no duplicate helper classes remain across test classes

---

## References

- `docs/specs/issue-647-upgrade-tck-themed-tutorials/2026-12-20-tck-restructuring-design.md` — design spec
- `docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md` — predecessor spec (TCK creation)
- `mvel3-core/src/test/java/org/mvel3/tck/FuzzyTest.java` — exemplar themed test
- `mvel3-core/src/test/java/org/mvel3/tck/TraitTest.java` — exemplar themed test
- `mvel3-core/src/test/java/org/mvel3/test/DualModeTest.java` — test infrastructure interface
- `/tmp/audit-core-tck.md` — full audit of core TCK tests
- `/tmp/audit-core-nontck.md` — full audit of core non-TCK tests
- `/tmp/audit-imperfect.md` — full audit of imperfect module tests
- GitHub #647 — upgrade TCK tests to themed tutorials
