# Test TCK Reorganization Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #534 — Reorganize test suite into TCK-style architecture
**Goal:** Reorganize ~2,595 tests from provenance-based structure into a TCK-style architecture organized by specification area, with all behaviour tests running both COMPILED and INTERPRETED modes.

**Architecture:** Extract shared `ExecutionMode` enum and `DualModeTest` base class. Create TCK test classes by specification area. Migrate all behaviour tests into TCK classes with dual-mode parameterization. Absorb compat tests by rewriting to MVEL3 syntax. Keep MVEL2 limbo features as `@Disabled` documentation.

**Tech Stack:** JUnit 5, AssertJ, MVEL3 API (`MVEL.COMPILED`/`MVEL.INTERPRETED`)

## Global Constraints

- **No tests deleted** — every test must be accounted for in the new location. Test count must stay the same or increase, never decrease.
- **Build must pass after every batch** — incremental migration, not big-bang. Run `mvn test` after each batch.
- **JUnit 5 + AssertJ everywhere** — no JUnit 3/4 `Assert.assertEquals`.
- **All behaviour tests implement `DualModeTest`** — parameterized with `ExecutionMode`.
- **`assumeTrue(mode != X, "reason")` with documented reason** for mode-specific skips.
- **Test source root:** `mvel3-core/src/test/java/`
- **Existing test domain objects** (`org.mvel3.Foo`, `org.mvel3.Bar`, etc.) are canonical — compat/mvel2/res/ copies are NOT used in TCK.

---

## Batch 1: Infrastructure — ExecutionMode and DualModeTest

### Task 1: Extract ExecutionMode and create DualModeTest

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/test/ExecutionMode.java`
- Create: `mvel3-core/src/test/java/org/mvel3/test/DualModeTest.java`

**Produces:**
- `ExecutionMode` enum with `COMPILED` and `INTERPRETED` values, each implementing `Object eval(String expr, Set<String> imports, Map<String, Object> vars)`
- `DualModeTest` interface with `assertEval(ExecutionMode, String, Map, Object)`, `assertEval(ExecutionMode, String, Object)`, `getImports()` default, and `createTestMap()` default

- [ ] **Step 1: Create ExecutionMode enum**

```java
package org.mvel3.test;

import org.mvel3.MVEL;
import java.util.Map;
import java.util.Set;

public enum ExecutionMode {
    COMPILED {
        @Override
        public Object eval(String expr, Set<String> imports, Map<String, Object> vars) {
            return MVEL.COMPILED.executeExpression(expr, imports, vars);
        }
    },
    INTERPRETED {
        @Override
        public Object eval(String expr, Set<String> imports, Map<String, Object> vars) {
            return MVEL.INTERPRETED.executeExpression(expr, imports, vars);
        }
    };

    public abstract Object eval(String expr, Set<String> imports, Map<String, Object> vars);
}
```

- [ ] **Step 2: Create DualModeTest interface**

```java
package org.mvel3.test;

import org.mvel3.Bar;
import org.mvel3.Foo;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

public interface DualModeTest {

    default Set<String> getImports() {
        Set<String> imports = new HashSet<>();
        imports.add("java.util.List");
        imports.add("java.util.ArrayList");
        imports.add("java.util.HashMap");
        imports.add("java.util.Map");
        imports.add("java.math.BigDecimal");
        imports.add(Foo.class.getCanonicalName());
        imports.add(Bar.class.getCanonicalName());
        return imports;
    }

    default void assertEval(ExecutionMode mode, String expr, Map<String, Object> vars, Object expected) {
        Object result = mode.eval(expr, getImports(), new HashMap<>(vars));
        assertThat(result)
                .as("[%s] %s → expected %s but got %s", mode, expr, expected, result)
                .isEqualTo(expected);
    }

    default void assertEval(ExecutionMode mode, String expr, Object expected) {
        assertEval(mode, expr, new HashMap<>(), expected);
    }
}
```

- [ ] **Step 3: Compile to verify**

Run: `mvn test-compile -pl mvel3-core`
Expected: BUILD SUCCESS

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/test/ExecutionMode.java mvel3-core/src/test/java/org/mvel3/test/DualModeTest.java
git commit -m "feat(test): extract ExecutionMode enum and DualModeTest interface  Refs #534"
```

---

## Batch 2: Pilot — Create ArithmeticTest TCK class

This batch proves the full migration pattern end-to-end with one TCK category before scaling to all categories.

### Task 2: Create ArithmeticTest in org.mvel3.tck

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java`

**Consumes:** `ExecutionMode`, `DualModeTest` from Task 1

**Produces:** A working TCK test class with dual-mode parameterization, containing arithmetic tests migrated from `Mvel3InterpreterTest`

- [ ] **Step 1: Create ArithmeticTest with tests from Mvel3InterpreterTest**

Migrate the arithmetic-related tests from `Mvel3InterpreterTest` (methods: `integerLiteral`, `longLiteral`, `doubleLiteral`, `floatLiteral`, `integerAddition`, `integerSubtraction`, `integerMultiplication`, `integerDivision`, `mixedArithmeticTypesWidenToDouble`, `bigDecimalLiteral`, `intDivisionByZeroThrows`, `arithmeticPrecedence`, and the type parity tests: `intPlusIntStaysInt`, `intMinusIntStaysInt`, `intTimesIntStaysInt`, `intDivIntStaysInt`, `intModIntStaysInt`, `longPlusLongStaysLong`, `intPlusLongWidensToLong`, `doublePlusBigDecimalWidensToBigDecimal`, `bigDecimalPlusBigDecimalStaysBigDecimal`, `intPlusDoubleWidensToDouble`, `incrementStaysInt`, `forLoopIncrementStaysInt`).

```java
package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArithmeticTest implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerLiteral(ExecutionMode mode) {
        assertEval(mode, "42", 42);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void integerAddition(ExecutionMode mode) {
        assertEval(mode, "1 + 2", 3);
    }

    @ParameterizedTest
    @EnumSource(ExecutionMode.class)
    void intPlusIntStaysInt(ExecutionMode mode) {
        Object result = mode.eval("1 + 2", getImports(), Map.of());
        assertThat(result).isInstanceOf(Integer.class);
        assertThat(result).isEqualTo(3);
    }

    // ... remaining arithmetic tests follow the same pattern:
    // Copy from Mvel3InterpreterTest, change @Test to @ParameterizedTest @EnumSource,
    // add ExecutionMode parameter, use assertEval or mode.eval directly.
}
```

The pattern for every migrated test method is:
1. Change `@Test` → `@ParameterizedTest @EnumSource(ExecutionMode.class)`
2. Add `ExecutionMode mode` parameter
3. Replace direct `MVEL.COMPILED/INTERPRETED` calls with `mode.eval()` or `assertEval(mode, ...)`
4. Keep any `assumeTrue` for mode-specific skips

- [ ] **Step 2: Run tests to verify**

Run: `mvn test -pl mvel3-core -Dtest=org.mvel3.tck.ArithmeticTest`
Expected: All tests pass in both COMPILED and INTERPRETED modes

- [ ] **Step 3: Remove migrated methods from Mvel3InterpreterTest**

Remove only the methods that were moved to `ArithmeticTest`. Verify the original test class still compiles.

- [ ] **Step 4: Run full test suite to verify nothing broke**

Run: `mvn test -pl mvel3-core`
Expected: Same number of tests pass (or more, since dual-mode doubles the count for previously single-mode tests)

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java mvel3-core/src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java
git commit -m "feat(test): create ArithmeticTest TCK class — pilot migration  Refs #534"
```

---

## Batch 3: Migrate remaining Mvel3InterpreterTest → TCK categories

### Task 3: Create all TCK test classes and migrate Mvel3InterpreterTest

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/tck/StringTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/PropertyAccessTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/MethodInvocationTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/TypeCoercionTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/AssignmentTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/LambdaTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/ImportTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/MutationBlockTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/CastAndConversionTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` (emptied)
- Delete: `mvel3-core/src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` (use `ide_refactor_safe_delete` after empty)

**Consumes:** `ExecutionMode`, `DualModeTest` from Task 1

Each new TCK class follows the exact pattern from Task 2 (ArithmeticTest). The migration mapping from `Mvel3InterpreterTest` methods:

| TCK Class | Methods from Mvel3InterpreterTest |
|---|---|
| `StringTest` | `stringLiteral`, `stringConcatenation`, `stringConcatWithVariable`, `stringConcatWithNumber`, `stringLiteralWithNewline`, `stringLiteralWithTab`, `stringLiteralWithUnicode`, `stringLiteralWithBackslash`, `semicolonInStringLiteral`, `semicolonInStringLiteralInBlock` |
| `CollectionTest` | `emptyListLiteral`, `singleElementListLiteral`, `multiElementListLiteral`, `nestedListLiteral`, `listLiteralIndexed`, `listLiteralIndexedImmediately`, `emptyMapLiteral`, `singleEntryMapLiteral`, `multiEntryMapLiteral`, `mapLiteralAccess`, `mapWithExpressionValue`, `mapStringKeyQuoted`, `newArrayList`, `newHashMap`, `newSizedIntArray`, `newInitializedIntArray`, `multidimensionalArrayCreation`, `arrayLiteralCreation`, `newArrayWithLength`, `arrayElementAccessAfterCreation`, `arrayLengthAccess`, `listIndexAccess`, `mapKeyAccess`, `mapKeyAccessVariable`, `nestedMapAccess`, `nestedListIndexAccess`, `listSizeMethod`, `indexAccessInLoop` |
| `ControlFlowTest` | `ternaryTrue`, `ternaryFalse`, `ternaryWithExpression`, `nestedTernary`, `varDeclarationInBlock`, `multipleVarDeclarationsInOneStatement`, `topLevelBlock*`, `classicForLoop`, `forEachLoop`, `forLoopBreak`, `forLoopContinue`, `nestedForLoop`, `nestedForBreakOnlyInner`, `forLoopOverMapEntries`, `forLoopWithCollectionMethod`, `whileLoop`, `whileBreak`, `whileContinue`, `doWhileExecutesAtLeastOnce`, `switchMatchesCorrectCase*`, `tryCatchNoException*`, `finallyRunsOnReturn` |
| `OperatorTest` | `bitwiseAndInt`, `bitwiseOrInt`, `bitwiseXorInt`, `bitwiseAndLongWidens`, `equalityOperators`, `lessThanGreaterThan`, `nullComparison`, `logicalAnd`, `logicalOr`, `logicalShortCircuit`, `unaryNegation*`, `instanceOfTrue*` |
| `PropertyAccessTest` | `propertyAccessViaGetter*`, `intPropertyAccess`, `complexPropertyTernary`, `mixedPropertyAndArithmetic`, `intVariableAccess`, `stringVariableAccess`, `nullSafePropertyOnNull*` |
| `MethodInvocationTest` | `methodCallNoArgs*`, `methodOnStringVariable`, `newWithConstructorArgs*`, `fullyQualifiedStaticMethodCall*`, `staticMethodCallListOf*`, `staticFieldAccess` |
| `TypeCoercionTest` | `intPlusIntStaysInt*` (12 type parity tests), `intComparisonDoesNotWidenToDouble` |
| `AssignmentTest` | `variableAssignmentReturnsValue*`, `compoundAddAssignment*`, `preIncrement*`, `incrementInExpression` |
| `LambdaTest` | `lambdaStreamMap*`, `blockBodyLambdaWithReturn*`, `unboundMethodReference*`, `capturedVariableLiveReference*`, `lambdaShadowsOuterVariable`, `typedLambdaParam*` |
| `ImportTest` | `fullyQualifiedStaticMethodCall`, `unresolvedFqcnThrows`, `fqcnPropertyAccess`, `multiDotStaticMethodCall` |
| `MutationBlockTest` | `compactWith*`, `modify*`, `with*` |
| `CastAndConversionTest` | `castIntToDouble`, `castObjectToSpecific`, `castToString` |

- [ ] **Step 1: Create each TCK class file** following the ArithmeticTest pattern

Each class:
```java
package org.mvel3.tck;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mvel3.parser.MvelParser;
import org.mvel3.test.DualModeTest;
import org.mvel3.test.ExecutionMode;
// ... additional imports per class

class <CategoryName>Test implements DualModeTest {

    @BeforeAll
    static void enableAntlrParser() {
        MvelParser.Factory.USE_ANTLR = true;
    }

    // Migrated test methods with @ParameterizedTest @EnumSource(ExecutionMode.class)
}
```

- [ ] **Step 2: Move test methods from Mvel3InterpreterTest to their TCK categories**

For each method: copy to target TCK class, convert annotations, remove from source.

- [ ] **Step 3: Delete empty Mvel3InterpreterTest**

Use `ide_refactor_safe_delete` after all methods have been moved.

- [ ] **Step 4: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All tests pass. Test count should be >= original since all tests now run in both modes.

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/ mvel3-core/src/test/java/org/mvel3/interpreter/
git commit -m "feat(test): migrate Mvel3InterpreterTest → TCK categories  Refs #534"
```

---

## Batch 4: Migrate MVELCompilerTest + standalone tests

### Task 4: Migrate MVELCompilerTest → TCK and API

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/api/MapContextTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/api/ListContextTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/api/PojoContextTest.java`
- Modify/Delete: `mvel3-core/src/test/java/org/mvel3/MVELCompilerTest.java`

**Consumes:** `ExecutionMode`, `DualModeTest` from Task 1

MVELCompilerTest method mapping (30 methods):
- **API (map):** `testMapEvaluator`, `testMapEvaluatorWithGenerics`, `testMapEvaluatorReturns`, `testMapEvalutorInputs`, `testRootObjectWithMapEvaluator` → `MapContextTest`
- **API (list):** `testListEvaluator`, `testListEvaluatorWithGenerics`, `testListEvaluatorReturns` → `ListContextTest`
- **API (pojo):** `testPojoEvalutorInputs`, `testPojoContextCamelCaseEvaluator`, `testPojoContextRecordEvaluator`, `testPojoContextRecordEvaluatorWithGenerics`, `testPojoContextMixed`, `testPojoEvaluatorReturns` → `PojoContextTest`
- **Assignment:** `testMapPostfixIncrement`, `testMapPrefixIncrement`, `testMapPostfixIncrementReturn`, `testMapPrefixIncrementReturn` → `tck/AssignmentTest`
- **Method invocation:** `testListContainsMethodCall`, `testStringMatchesMethodCall`, `testContainsInBlockStatement` → `tck/MethodInvocationTest`
- **Operator:** `testInfixContainsOperator`, `testUnregisteredOperatorError`, `testParameterizedInfixOperator`, `testMultiArgInfixOperator`, `testInstanceOperatorPerCall`, `testInstanceOperatorWithVariableArg`, `testImperfectNamedOperator`, `testImperfectSymbolicOperator`, `testManagedOperator` → `tck/OperatorTest`

API test classes test the builder surface and don't use `DualModeTest` — they test specific API paths (map/list/pojo) which are inherently compiled. Inner context classes (`ContextCamelCase`, `ContextRecord`, `ContextMixed`) move with their tests.

- [ ] **Step 1: Create API test classes and move API tests with their context classes**
- [ ] **Step 2: Move behaviour tests to existing TCK classes** (AssignmentTest, MethodInvocationTest, OperatorTest)
- [ ] **Step 3: Convert behaviour tests to dual-mode** where possible
- [ ] **Step 4: Delete empty MVELCompilerTest** (use `ide_refactor_safe_delete`)
- [ ] **Step 5: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All tests pass

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/api/ mvel3-core/src/test/java/org/mvel3/tck/ mvel3-core/src/test/java/org/mvel3/MVELCompilerTest.java
git commit -m "feat(test): migrate MVELCompilerTest → TCK and API classes  Refs #534"
```

### Task 5: Migrate TypesAndInferenceTest and other standalone tests

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/TypeCoercionTest.java` (add tests)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/PropertyAccessTest.java` (add tests)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/MethodInvocationTest.java` (add tests)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/AssignmentTest.java` (add tests)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/CastAndConversionTest.java` (add tests)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java` (add tests)
- Create: `mvel3-core/src/test/java/org/mvel3/api/ExceptionHierarchyTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/api/ClassFilterTest.java` (move from org.mvel3)
- Create: `mvel3-core/src/test/java/org/mvel3/api/BatchCompilationTest.java` (move + merge BatchCompilationTest and MVELBatchCompilerTest)
- Create: `mvel3-core/src/test/java/org/mvel3/api/PersistenceTest.java` (move from MVELPersistenceTest)
- Modify/Delete: `mvel3-core/src/test/java/org/mvel3/TypesAndInferenceTest.java`
- Modify/Delete: `../../mvel3-core/src/test/java/org/mvel3/api/MVELExceptionHierarchyTest.java`
- Modify/Delete: `../../mvel3-core/src/test/java/org/mvel3/api/ClassFilterTest.java`
- Modify/Delete: `mvel3-core/src/test/java/org/mvel3/BatchCompilationTest.java`
- Modify/Delete: `mvel3-core/src/test/java/org/mvel3/MVELBatchCompilerTest.java`
- Modify/Delete: `../../mvel3-core/src/test/java/org/mvel3/api/MVELPersistenceTest.java`

TypesAndInferenceTest (~75 methods) is primarily behaviour tests that run COMPILED-only. Categorize each method into its TCK category and convert to dual-mode. The method mapping:
- ~40 → TypeCoercionTest
- ~10 → API (variable analysis/metadata tests)
- ~5 → PropertyAccessTest
- ~5 → MethodInvocationTest
- ~5 → AssignmentTest
- ~3 → CastAndConversionTest
- ~3 → ArithmeticTest

CrossPathConsistencyTest stays in `org.mvel3.tck` — its purpose (asserting path agreement) remains valuable.

- [ ] **Step 1: Categorize each TypesAndInferenceTest method** and move to appropriate TCK class
- [ ] **Step 2: Convert to dual-mode** using DualModeTest pattern
- [ ] **Step 3: Move standalone test classes** to API package
- [ ] **Step 4: Move CrossPathConsistencyTest** to `org.mvel3.tck` package (use `ide_move_file`)
- [ ] **Step 5: Delete empty source classes** (use `ide_refactor_safe_delete`)
- [ ] **Step 6: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All tests pass

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/
git commit -m "feat(test): migrate standalone tests → TCK and API  Refs #534"
```

---

## Batch 5: Absorb compat/mvel3 adapted tests → TCK

This is the largest batch (~830 tests across 38 classes). Each adapted test class maps to one or more TCK categories.

### Task 6: Absorb arithmetic, comparison, assignment adapted tests

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/AssignmentTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/ArithmeticAdaptedTest.java` (after all methods moved)
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/ComparisonAdaptedTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/CompoundAssignmentOperatorAdaptedTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/LiteralParsingAdaptedTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/LiteralBooleanPrecedenceAdaptedTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/CompileArithmeticIdentifierAdaptedTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/EqualityComparisonAdaptedTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/RelationalComparisonAdaptedTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/TernaryOpPriorityAdaptedTest.java`
- Delete: `mvel3-core/src/test/java/org/mvel3/compat/mvel3/PrimitiveTypesAdaptedTest.java`

Source → target mapping (~330 tests):
| Source class | Tests | Target TCK class |
|---|---|---|
| `ArithmeticAdaptedTest` | 123 | `ArithmeticTest` + `TypeCoercionTest` |
| `ComparisonAdaptedTest` | 69 | `OperatorTest` |
| `CompoundAssignmentOperatorAdaptedTest` | 19 | `AssignmentTest` |
| `LiteralParsingAdaptedTest` | 17 | `ArithmeticTest` (numeric literals) + `StringTest` (string literals) + `CollectionTest` (collection literals) |
| `LiteralBooleanPrecedenceAdaptedTest` | 12 | `OperatorTest` |
| `CompileArithmeticIdentifierAdaptedTest` | 10 | `ArithmeticTest` |
| `EqualityComparisonAdaptedTest` | 3 | `OperatorTest` |
| `RelationalComparisonAdaptedTest` | 6 | `OperatorTest` |
| `TernaryOpPriorityAdaptedTest` | 2 | `ControlFlowTest` |
| `PrimitiveTypesAdaptedTest` | 2 | `TypeCoercionTest` |

**Conversion pattern** for each adapted test method:

Before (adapted test):
```java
@Test
void testAdd() {
    assertThat(executeExpression("1 + 2", Map.of())).isEqualTo(3);
}
```

After (TCK test):
```java
@ParameterizedTest
@EnumSource(ExecutionMode.class)
void add(ExecutionMode mode) {
    assertEval(mode, "1 + 2", 3);
}
```

Changes:
1. `@Test` → `@ParameterizedTest @EnumSource(ExecutionMode.class)`
2. Add `ExecutionMode mode` parameter
3. Replace `executeExpression(expr, vars)` → `assertEval(mode, expr, vars, expected)` or `mode.eval(expr, getImports(), vars)`
4. Replace `assertThat(...).isEqualTo(...)` → `assertEval(mode, ...)` where applicable
5. Strip `test` prefix from method names (JUnit 5 convention)
6. `@Disabled` tests stay `@Disabled` with their reason

For tests using `createTestMap()`: override `createTestMap()` in the TCK class or pass the map inline. The adapted tests' `createTestMap()` creates `Foo`, `Order`, `Person` etc. — these use `org.mvel3.Foo` (canonical), not compat/mvel2/res/ copies.

For tests using `executeExpressionWithDefaultVariables()`: inline the logic into the test or factor into a helper.

- [ ] **Step 1: Move adapted test methods to TCK classes** following the conversion pattern
- [ ] **Step 2: Handle `@Disabled` tests** — keep disabled with reason in target TCK class
- [ ] **Step 3: Delete empty adapted source classes** (use `ide_refactor_safe_delete`)
- [ ] **Step 4: Run full test suite**

Run: `mvn test -pl mvel3-core`

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/ mvel3-core/src/test/java/org/mvel3/compat/mvel3/
git commit -m "feat(test): absorb arithmetic/comparison/assignment adapted tests → TCK  Refs #534"
```

### Task 7: Absorb property access, control flow, collections adapted tests

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/PropertyAccessTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/MethodInvocationTest.java`
- Delete: adapted source classes after migration

Source → target mapping (~290 tests):
| Source class | Tests | Target TCK class |
|---|---|---|
| `PropertyAccessAdaptedTest` | 66 | `PropertyAccessTest` |
| `ControlFlowAdaptedTest` | 52 | `ControlFlowTest` |
| `InlineCollectionsAdaptedTest` | 39 | `CollectionTest` |
| `CoreCollectionsAndMapsAdaptedTest` | 32 | `CollectionTest` |
| `ArraysAdaptedTest` | 18 | `CollectionTest` |
| `CoreMethodResolutionAdaptedTest` | 50 | `MethodInvocationTest` |
| `VarargAdaptedTest` | 5 | `MethodInvocationTest` |
| `CollectionElementByIndexAdaptedTest` | 1 | `CollectionTest` |
| `ScopeAdaptedTest` | 2 | `ControlFlowTest` |
| `TrailingBlanksAdaptedTest` | 3 | `ArithmeticTest` or `StringTest` (whitespace handling) |

Same conversion pattern as Task 6.

- [ ] **Step 1-5:** Follow same migration steps as Task 6

### Task 8: Absorb remaining adapted tests (operators, types, strings, functions, misc)

**Files:**
- Modify: existing TCK classes
- Create: `mvel3-core/src/test/java/org/mvel3/tck/FunctionTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/RegexTest.java`
- Delete: remaining adapted source classes

Source → target mapping (~210 tests):
| Source class | Tests | Target TCK class |
|---|---|---|
| `CoreOperatorsAdaptedTest` | 34 | `OperatorTest` |
| `CoreTypeCoercionAdaptedTest` | 32 | `TypeCoercionTest` |
| `TypesAndInferenceAdaptedTest` | 44 | `TypeCoercionTest` + `PropertyAccessTest` |
| `CoreImportsAdaptedTest` | 34 | `ImportTest` |
| `CoreStringAdaptedTest` | 17 | `StringTest` |
| `FunctionsAdaptedTest` | 17 | `FunctionTest` |
| `WithAdaptedTest` | 23 | `MutationBlockTest` |
| `MutationsAdaptedTest` | 19 | `PropertyAccessTest` (property mutation) |
| `CommentParsingAdaptedTest` | 21 | `StringTest` (comment handling) or new `ParsingTest` |
| `RegularExpressionAdaptedTest` | 10 | `RegexTest` |
| `ProjectionsAdaptedTest` | 19 | see below |
| `CoreMiscAdaptedTest` | 25 | distribute to relevant TCK classes |
| `CoreRegressionAdaptedTest` | 19 | distribute to relevant TCK classes |
| `FailureAdaptedTest` | 15 | distribute to relevant TCK classes (error cases) |
| `MvelCompileExpNullSafeAdaptedTest` | 5 | `PropertyAccessTest` |
| `I18nAdaptedTest` | 1 | `StringTest` |
| `StringConcatWithHashAdaptedTest` | 2 | `StringTest` |
| `StaticMethodImportAdaptedTest` | 1 | `ImportTest` |

**ProjectionsAdaptedTest (19 tests):** Tests that use lambda/stream rewrites of MVEL2 projections → `CollectionTest` or `LambdaTest`. Tests that test actual MVEL2 projection syntax → `tck/compat/ProjectionTest` as `@Disabled`.

- [ ] **Step 1-5:** Follow same migration steps as Task 6

---

## Batch 6: Handle compat/mvel2 remnants

### Task 9: Identify unique mvel2 tests and absorb or archive

**Files:**
- Create: `mvel3-core/src/test/java/org/mvel3/tck/compat/EmptyOperatorTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/compat/IsDefOperatorTest.java`
- Create: `mvel3-core/src/test/java/org/mvel3/tck/compat/package-info.java`
- Delete: entire `mvel3-core/src/test/java/org/mvel3/compat/` directory (after verification)

The compat/mvel2 and compat/mvel3 adapted tests are 1:1 pairs. After absorbing all adapted tests in Batch 5, the mvel2 versions are redundant EXCEPT for:
1. Tests marked `@KnownCompatibility` with features not in the adapted set
2. Tests for unported features (`empty`, `isdef`, `foreach`, projections, `soundslike`, `strsim`, etc.)

**Process:**
1. For each mvel2 test class, compare with its adapted counterpart
2. Identify any test method in mvel2 that has no adapted counterpart
3. If the test covers a supported MVEL3 feature → rewrite to MVEL3 syntax and add to TCK
4. If the test covers an unported feature → move to `tck/compat/` as `@Disabled`

- [ ] **Step 1: Create tck/compat package with package-info**

```java
/**
 * MVEL2 features not yet ported to MVEL3.
 * Tests are {@code @Disabled} and serve as living documentation of the feature gap.
 * When a feature is implemented, its tests should be enabled and moved to the
 * appropriate {@code org.mvel3.tck} category.
 */
package org.mvel3.tck.compat;
```

- [ ] **Step 2: Create EmptyOperatorTest**

```java
package org.mvel3.tck.compat;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

@Disabled("MVEL2 'empty' operator not yet implemented in MVEL3 — see #534")
class EmptyOperatorTest {

    @Test
    void emptyStringIsEmpty() {
        // MVEL2: x == empty  →  MVEL3 equivalent: x == null || x.isEmpty()
        // Original: assertThat(eval("x == empty", Map.of("x", ""))).isEqualTo(true);
    }

    @Test
    void nullIsEmpty() {
        // MVEL2: x == empty  →  x is null
        // Original: assertThat(eval("x == empty", Map.of("x", null))).isEqualTo(true);
    }

    // ... remaining empty operator tests from compat/mvel2/CoreOperatorsTests
}
```

- [ ] **Step 3: Create IsDefOperatorTest** (same pattern)

- [ ] **Step 4: Diff each mvel2 class against its adapted counterpart** to find unique tests

For each pair (e.g., `ArithmeticTests` vs `ArithmeticAdaptedTest`):
- Compare method names
- For methods only in mvel2: check if the feature is supported in MVEL3
- If supported: rewrite and add to TCK
- If not supported: add to `tck/compat/` as `@Disabled`

- [ ] **Step 5: Delete compat directory** after all unique tests are accounted for

Use `ide_refactor_safe_delete` on individual classes, then remove the package directories.

Also delete:
- `Mvel3TestSupport.java` (shim — no longer needed)
- `AbstractTest.java` (JUnit 3 base — no longer needed)
- `KnowledgeHelperFixerTest` (Drools-specific — may need separate home)
- `Mvel3TestSupportTest.java` (tests the shim — no longer needed)
- `AbstractTestAssertionsTest.java` (tests the base — no longer needed)
- Domain objects in `compat/mvel2/res/` (use canonical `org.mvel3.*` instead)

- [ ] **Step 6: Run full test suite**

Run: `mvn test -pl mvel3-core`

- [ ] **Step 7: Verify test count** — total tests should be >= the original count

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/
git commit -m "feat(test): absorb compat/mvel2 remnants, create tck/compat for limbo features  Refs #534"
```

---

## Batch 7: Reorganize non-behaviour test packages

### Task 10: Move internal and lambda tests to final packages

**Files:**
- Move: `../../mvel3-core/src/test/java/org/mvel3/internal/EvalContextTest.java` → `org/mvel3/internal/EvalContextTest.java`
- Move: `../../mvel3-core/src/test/java/org/mvel3/internal/PropertyResolverTest.java` → `org/mvel3/internal/PropertyResolverTest.java`
- Move: `../../mvel3-core/src/test/java/org/mvel3/internal/TypeResolveTest.java` → `org/mvel3/internal/TypeResolveTest.java`
- Move: `../../mvel3-core/src/test/java/org/mvel3/internal/OperatorRegistryTest.java` → `org/mvel3/internal/OperatorRegistryTest.java`
- Move: `../../mvel3-core/src/test/java/org/mvel3/internal/ReadPropertiesTest.java` → `org/mvel3/internal/ReadPropertiesTest.java`

Use `ide_move_file` for all moves to update package declarations and imports.

Parser and transpiler test classes stay in their current packages — they're already correctly organized:
- `org.mvel3.parser` / `org.mvel3.parser.antlr4` — parser tests
- `org.mvel3.transpiler` — transpiler tests (already just ReadPropertiesTest after move)
- `org.mvel3` → `MVELTranspilerTest`, `ConstraintTranspilerTest`, `CompilationUnitTranspilerTest` stay (source assertion tests are correctly positioned)

Lambda test classes stay in their current packages:
- `org.mvel3.javalambda` — lambda extraction tests
- `org.mvel3.lambdaextractor` — lambda persistence tests

- [ ] **Step 1: Move internal test classes** using `ide_move_file`
- [ ] **Step 2: Move operator fixture classes** with their test
- [ ] **Step 3: Run full test suite**

Run: `mvn test -pl mvel3-core`

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/
git commit -m "feat(test): reorganize internal test packages  Refs #534"
```

---

## Batch 8: Final verification and cleanup

### Task 11: Verify test count and clean up empty directories

**Files:**
- Delete: empty directories left behind by migrations
- Modify: `docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md` (mark as implemented)

- [ ] **Step 1: Count tests and verify**

Run: `mvn test -pl mvel3-core 2>&1 | grep -E 'Tests run:'`

Compare total test count against the original baseline (~2,595). The count should be **higher** (since tests that previously ran single-mode now run dual-mode).

- [ ] **Step 2: Verify package structure matches spec**

Expected packages under `src/test/java/org/mvel3/`:
```
test/           — ExecutionMode, DualModeTest
tck/            — ArithmeticTest, StringTest, CollectionTest, ControlFlowTest, OperatorTest,
                  PropertyAccessTest, MethodInvocationTest, TypeCoercionTest, AssignmentTest,
                  LambdaTest, FunctionTest, ImportTest, MutationBlockTest, CastAndConversionTest,
                  RegexTest, CrossPathConsistencyTest
tck/compat/     — EmptyOperatorTest, IsDefOperatorTest (+ others, all @Disabled)
api/            — MapContextTest, ListContextTest, PojoContextTest, BatchCompilationTest,
                  PersistenceTest, ClassFilterTest, ExceptionHierarchyTest
internal/       — EvalContextTest, PropertyResolverTest, TypeResolveTest, OperatorRegistryTest,
                  ReadPropertiesTest
parser/         — (unchanged)
parser/antlr4/  — (unchanged)
transpiler/     — (unchanged, source assertion tests stay at org.mvel3 level)
javalambda/     — (unchanged)
lambdaextractor/ — (unchanged)
```

No `compat/` directory should exist.
No `interpreter/` directory should exist (Mvel3InterpreterTest is gone).

- [ ] **Step 3: Clean up empty directories**

```bash
find mvel3-core/src/test/java/org/mvel3/compat -type d -empty -delete 2>/dev/null
find mvel3-core/src/test/java/org/mvel3/interpreter -type d -empty -delete 2>/dev/null
```

- [ ] **Step 4: Run full test suite one final time**

Run: `mvn test -pl mvel3-core`
Expected: BUILD SUCCESS, all tests pass

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat(test): complete TCK reorganization — verify and clean up  Closes #534"
```

---

## References

- [docs/specs/test-tck-reorg/2026-12-06-test-tck-architecture-design.md] — design spec this plan implements
- [mvel3-core/src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java] — primary source of dual-mode tests
- [mvel3-core/src/test/java/org/mvel3/MVELCompilerTest.java] — behaviour tests misnamed as compiler tests
- [mvel3-core/src/test/java/org/mvel3/compat/mvel3/ArithmeticAdaptedTest.java] — exemplar adapted test class
- [mvel3-core/src/test/java/org/mvel3/compat/mvel2/ArithmeticTests.java] — exemplar mvel2 compat test class
- [GitHub #534] — focal issue for this work
