# Importable Operator Functions Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-580-importable-operators/2026-12-07-importable-operator-functions-design.md`
**Focal issue:** #580 — importable-operator-functions
**Issue group:** #580

**Goal:** Implement four MVEL2 custom operators as importable static methods
in `org.mvel3.operators`, then enable 14 disabled tests rewritten to use
function-call syntax.

**Architecture:** Create `Soundex` utility class (ported from MVEL2) and
`Operators` facade with four static methods. Tests import `Operators` as
a class and call `Operators.soundslike(a, b)` etc. No transpiler changes
needed — these are ordinary static method calls.

**Tech Stack:** Java 17, JUnit 5, AssertJ

## Global Constraints

- No new dependencies — Soundex and similarity are ported from MVEL2
- All tests must pass in both `COMPILED` and `INTERPRETED` execution modes
- `Operators` class is `public final` with private constructor (utility class)
- `Soundex` class is package-private (internal implementation detail)

---

## Batch 1: Implementation and Tests

### Task 1: Create Soundex utility and Operators class

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/operators/Soundex.java`
- Create: `mvel3-core/src/main/java/org/mvel3/operators/Operators.java`

**Interfaces:**
- Produces:
  - `Operators.soundslike(String a, String b)` → `boolean`
  - `Operators.strsim(String a, String b)` → `float`
  - `Operators.isdef(String varName, Map<?,?> context)` → `boolean`
  - `Operators.convertableTo(Object value, Class<?> type)` → `boolean`
  - `Soundex.soundex(String s)` → `String` (package-private)

- [ ] **Step 1: Create `Soundex.java`**

Port from MVEL2's `org.mvel2.util.Soundex`. Package-private class.

```java
package org.mvel3.operators;

class Soundex {

    private static final char[] MAP = {
        //A   B    C    D    E    F    G    H    I    J    K    L    M
        '0', '1', '2', '3', '0', '1', '2', '0', '0', '2', '2', '4', '5',
        //N  O   P   W   R   S   T   U   V   W   X   Y   Z
        '5', '0', '1', '2', '6', '2', '3', '0', '1', '0', '2', '0', '2'
    };

    static String soundex(String s) {
        char[] ca = s.toUpperCase().toCharArray();
        StringBuilder res = new StringBuilder();
        char c, prev = '?';

        for (int i = 0; i < ca.length && res.length() < 4 && (c = ca[i]) != ','; i++) {
            if (c >= 'A' && c <= 'Z' && c != prev) {
                prev = c;
                char m = MAP[c - 'A'];
                if (m != '0') {
                    res.append(m);
                }
            }
        }

        if (res.length() == 0) {
            return null;
        }

        for (int i = res.length(); i < 4; i++) {
            res.append('0');
        }

        return res.toString();
    }
}
```

Use `ide_create_file` for immediate indexing.

- [ ] **Step 2: Create `Operators.java`**

```java
package org.mvel3.operators;

import java.util.Map;
import java.util.Set;

public final class Operators {

    private Operators() {}

    public static boolean soundslike(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        String sa = Soundex.soundex(a);
        String sb = Soundex.soundex(b);
        if (sa == null || sb == null) {
            return false;
        }
        return sa.equals(sb);
    }

    public static float strsim(String a, String b) {
        if (a == null || b == null) {
            return a == null && b == null ? 1f : 0f;
        }

        char[] c1 = a.toCharArray();
        char[] c2 = b.toCharArray();

        char[] comp;
        char[] against;

        float same = 0;
        float baselength;

        if (c1.length > c2.length) {
            baselength = c1.length;
            comp = c1;
            against = c2;
        } else {
            baselength = c2.length;
            comp = c2;
            against = c1;
        }

        int cur = 0;
        while (cur < comp.length && cur < against.length) {
            if (comp[cur] == against[cur]) {
                same++;
            }
            cur++;
        }

        return same / baselength;
    }

    public static boolean isdef(String varName, Map<?, ?> context) {
        return context != null && context.containsKey(varName);
    }

    private static final Set<Class<?>> WIDENING_TARGETS_BYTE = Set.of(
            Short.class, Integer.class, Long.class, Float.class, Double.class,
            short.class, int.class, long.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_SHORT = Set.of(
            Integer.class, Long.class, Float.class, Double.class,
            int.class, long.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_CHAR = Set.of(
            Integer.class, Long.class, Float.class, Double.class,
            int.class, long.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_INT = Set.of(
            Long.class, Float.class, Double.class,
            long.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_LONG = Set.of(
            Float.class, Double.class, float.class, double.class);
    private static final Set<Class<?>> WIDENING_TARGETS_FLOAT = Set.of(
            Double.class, double.class);

    public static boolean convertableTo(Object value, Class<?> type) {
        if (value == null) {
            return false;
        }
        if (type.isInstance(value)) {
            return true;
        }
        Class<?> valueClass = value.getClass();
        if (valueClass == Byte.class) return WIDENING_TARGETS_BYTE.contains(type);
        if (valueClass == Short.class) return WIDENING_TARGETS_SHORT.contains(type);
        if (valueClass == Character.class) return WIDENING_TARGETS_CHAR.contains(type);
        if (valueClass == Integer.class) return WIDENING_TARGETS_INT.contains(type);
        if (valueClass == Long.class) return WIDENING_TARGETS_LONG.contains(type);
        if (valueClass == Float.class) return WIDENING_TARGETS_FLOAT.contains(type);
        return false;
    }
}
```

Use `ide_create_file` for immediate indexing.

- [ ] **Step 3: Verify compilation**

Run: `mvn compile -pl mvel3-core -q`
Expected: BUILD SUCCESS

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/operators/
git commit -m "feat: add importable operator functions (soundslike, strsim, isdef, convertableTo)

Ports MVEL2's Soundex and similarity algorithms. Adds isdef for map
key existence and convertableTo for runtime type convertibility checks.

Refs #580"
```

### Task 2: Rewrite and enable soundex tests (5 tests)

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java` (lines 976–1004)

**Interfaces:**
- Consumes: `org.mvel3.operators.Operators.soundslike(String, String)` → `boolean`

The tests use `evalWithComparisonTestMap(expr)` which calls
`executeExpression(expr, getComparisonTestImports(), createComparisonTestMap())`.
We need to add `Operators` to `getComparisonTestImports()` so expressions can
call `Operators.soundslike(a, b)`.

- [ ] **Step 1: Add Operators to getComparisonTestImports()**

In `getComparisonTestImports()` (line 732), add:
```java
imports.add(org.mvel3.operators.Operators.class.getCanonicalName());
```

Use `ide_replace_member` on `getComparisonTestImports` with the full body
including the new import line.

- [ ] **Step 2: Write soundex test bodies and remove @Disabled**

Replace each empty test with function-call expressions. Use
`ide_edit_member` for each method.

```java
@Test
void soundex() {
    assertThat(evalWithComparisonTestMap("Operators.soundslike(\"Robert\", \"Rupert\")")).isEqualTo(true);
}

@Test
void soundex2() {
    assertThat(evalWithComparisonTestMap("Operators.soundslike(\"cat\", \"kat\")")).isEqualTo(true);
}

@Test
void soundex3() {
    assertThat(evalWithComparisonTestMap("Operators.soundslike(\"Mark\", \"Marque\")")).isEqualTo(true);
}

@Test
void soundex4() {
    assertThat(evalWithComparisonTestMap("Operators.soundslike(\"cat\", \"dog\")")).isEqualTo(false);
}

@Test
void soundex5() {
    assertThat(evalWithComparisonTestMap("Operators.soundslike(\"hello\", \"jello\")")).isEqualTo(false);
}
```

- [ ] **Step 3: Run soundex tests**

Run: `mvn test -pl mvel3-core -Dtest=OperatorTest#soundex+soundex2+soundex3+soundex4+soundex5`
Expected: 5 tests PASS

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java
git commit -m "test: enable 5 soundex tests with function-call syntax

Refs #580"
```

### Task 3: Rewrite and enable similarity, convertableTo, and isdef tests (9 tests)

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java` (lines 991–1087)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java` (line 543–546)

**Interfaces:**
- Consumes:
  - `Operators.strsim(String, String)` → `float`
  - `Operators.isdef(String, Map)` → `boolean`
  - `Operators.convertableTo(Object, Class)` → `boolean`

For `isdef` tests, the context map must be available as a variable inside
the expression. The `createComparisonTestMap()` already puts various
variables into the map. For `isdef` tests, the expression needs access
to the map itself — add a self-reference entry `"ctx"` pointing to the map.

For `ControlFlowTest.ternaryIsdef()`, use the same pattern: add `Operators`
to `CF_IMPORTS` and add `"ctx"` to `createControlFlowVars()`.

- [ ] **Step 1: Add ctx self-reference to createComparisonTestMap()**

In `createComparisonTestMap()` (line 744), add at the end before return:
```java
map.put("ctx", map);
```

Use `ide_replace_member` on `createComparisonTestMap`.

- [ ] **Step 2: Write similarity1 test body and remove @Disabled**

```java
@Test
void similarity1() {
    assertThat((float) evalWithComparisonTestMap("Operators.strsim(\"foobar\", \"fubar\")")).isGreaterThan(0.0f);
}
```

- [ ] **Step 3: Write convertableTo test body and remove @Disabled**

```java
@Test
void convertableTo() {
    assertThat(evalWithComparisonTestMap("Operators.convertableTo(42, String.class)")).isEqualTo(false);
}
```

- [ ] **Step 4: Write isdef test bodies and remove @Disabled (6 tests)**

```java
@Test
void isDefOperator() {
    assertThat(evalWithComparisonTestMap("Operators.isdef(\"data\", ctx)")).isEqualTo(true);
}

@Test
void isDefOperator2() {
    assertThat(evalWithComparisonTestMap("Operators.isdef(\"nonexistent\", ctx)")).isEqualTo(false);
}

@Test
void isDefOperator3() {
    assertThat(evalWithComparisonTestMap("Operators.isdef(\"data\", ctx) && data == \"cat\"")).isEqualTo(true);
}

@Test
void isDefOperator4() {
    assertThat(evalWithComparisonTestMap("!Operators.isdef(\"nonexistent\", ctx)")).isEqualTo(true);
}

@Test
void isDefOperator5() {
    assertThat(evalWithComparisonTestMap("Operators.isdef(\"data\", ctx) ? data : \"default\"")).isEqualTo("cat");
}

@Test
void isDefOperator6() {
    assertThat(evalWithComparisonTestMap("Operators.isdef(\"data\", ctx) && Operators.isdef(\"sentence\", ctx)")).isEqualTo(true);
}
```

- [ ] **Step 5: Add Operators to CF_IMPORTS and ctx to ControlFlowTest vars**

In `ControlFlowTest`, add `Operators.class.getCanonicalName()` to `CF_IMPORTS`
(line 41) and add `map.put("ctx", map)` to `createControlFlowVars()` (line 49).

- [ ] **Step 6: Write ternaryIsdef test body and remove @Disabled**

```java
@ParameterizedTest
@EnumSource(ExecutionMode.class)
void ternaryIsdef(ExecutionMode mode) {
    Map<String, Object> vars = createControlFlowVars();
    vars.put("name", "Mark");
    assertEvalCF(mode, "Operators.isdef(\"name\", ctx) ? name : \"unknown\"", vars, "Mark");
}
```

Note: change from `@Test` to `@ParameterizedTest` with `@EnumSource` to run in
both modes, following the ControlFlowTest convention for dual-mode tests.

- [ ] **Step 7: Run all 9 tests**

Run: `mvn test -pl mvel3-core -Dtest=OperatorTest#similarity1+convertableTo+isDefOperator+isDefOperator2+isDefOperator3+isDefOperator4+isDefOperator5+isDefOperator6,ControlFlowTest#ternaryIsdef`
Expected: 9 tests PASS (ternaryIsdef runs twice — COMPILED and INTERPRETED)

- [ ] **Step 8: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: BUILD SUCCESS, no regressions

- [ ] **Step 9: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java
git add mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java
git commit -m "test: enable similarity, convertableTo, and isdef tests (9 tests)

Rewrites all remaining disabled operator tests to function-call syntax.
Adds ctx self-reference to test maps for isdef expressions.

Closes #580"
```

## References

- `docs/specs/issue-580-importable-operators/2026-12-07-importable-operator-functions-design.md` — design spec
- `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java:732-780` — test helpers (getComparisonTestImports, createComparisonTestMap, evalWithComparisonTestMap)
- `mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java:41-77` — CF_IMPORTS, createControlFlowVars, evalCF helpers
- `mvel3-core/src/test/java/org/mvel3/test/DualModeTest.java` — dual-mode test interface
- `mvel3-core/src/test/java/org/mvel3/test/ExecutionMode.java` — COMPILED/INTERPRETED enum
- `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/util/Soundex.java` — MVEL2 Soundex source
- `/Users/mdproctor/dev/workspace/mvel/src/main/java/org/mvel2/util/ParseTools.java:1962` — MVEL2 similarity source
- GitHub #580 — focal issue
- GitHub #505 — pluggable infix operators (future)
