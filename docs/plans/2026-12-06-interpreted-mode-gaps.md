# Close INTERPRETED Mode Gaps — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #535 — epic: close INTERPRETED mode gaps identified by TCK
**Issue group:** #544, #543, #536, #537, #538, #539, #540, #541, #542

**Goal:** Remove all `assumeTrue(mode != ExecutionMode.INTERPRETED, ...)` skips from TCK tests by implementing the missing interpreter capabilities.

**Architecture:** The interpreter (`Mvel3InterpreterVisitor`) walks the ANTLR4 parse tree directly. Most gaps are surgical: missing operator cases, missing visitor methods, or incomplete resolution logic. The largest gap (#544, ~125 tests) is a parse-level routing issue — the grammar's `mvelStart` rule doesn't accept bare block statements without braces, but the visitor code for blocks is already complete.

**Tech Stack:** Java 17+, ANTLR4 4.13.2, JUnit 5, AssertJ

## Global Constraints

- All changes in `mvel3-core/` module
- Tests run with: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"`
- Each task removes `assumeTrue` skips, then implements the fix
- Grammar changes require `mvn generate-sources -pl mvel3-core` to regenerate parser
- Every commit references an issue: `Refs #N` or `Closes #N`

---

## Batch 1: Block statement parsing (#544)

This is the linchpin — once bare blocks parse correctly, ~125 tests become active and reveal the true scope of remaining issues.

### Task 1: Extend mvelStart grammar rule and update visitor

**Files:**
- Modify: `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4:13-16`
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:35-47`

**Interfaces:**
- Consumes: existing `blockStatement` grammar rule, existing `visitBlockStatement` visitor method
- Produces: `mvelStart` now accepts `blockStatement+ EOF`, `visitMvelStart` handles bare block statements

- [ ] **Step 1: Remove `assumeTrue` skips from a representative block test**

Pick a simple block test from `ControlFlowTest.java`. Remove the skip on line 613:

```java
// REMOVE this line from testIfElseReturnsValue (line 613):
// Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED: block with if/return not supported");
```

- [ ] **Step 2: Run the test to confirm it fails in INTERPRETED mode**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ControlFlowTest#testIfElseReturnsValue"`
Expected: FAIL with `MVELParseException` — confirms the parse routing issue.

- [ ] **Step 3: Extend the mvelStart grammar rule**

In `mvel3-core/src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4`, change `mvelStart` from:

```antlr
mvelStart
    : mvelExpression SEMI? EOF
    | block EOF
    ;
```

To:

```antlr
mvelStart
    : mvelExpression SEMI? EOF
    | block EOF
    | blockStatement+ EOF
    ;
```

- [ ] **Step 4: Regenerate the ANTLR4 parser**

Run: `mvn generate-sources -pl mvel3-core`
Expected: BUILD SUCCESS, generated parser files updated in `target/generated-sources/antlr4/`.

- [ ] **Step 5: Update visitMvelStart to handle bare block statements**

In `Mvel3InterpreterVisitor.java`, update `visitMvelStart` (lines 35-47). The method currently handles `mvelExpression` and `block`. Add handling for the new `blockStatement+` alternative:

```java
@Override
public Object visitMvelStart(Mvel3Parser.MvelStartContext ctx) {
    if (ctx.mvelExpression() != null) {
        return visit(ctx.mvelExpression());
    }
    if (ctx.block() != null) {
        try {
            return visit(ctx.block());
        } catch (ReturnValue rv) {
            return rv.getValue();
        }
    }
    if (!ctx.blockStatement().isEmpty()) {
        try {
            Object result = null;
            for (var bs : ctx.blockStatement()) {
                result = visit(bs);
            }
            return result;
        } catch (ReturnValue rv) {
            return rv.getValue();
        }
    }
    return null;
}
```

- [ ] **Step 6: Run the representative test to confirm it passes**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ControlFlowTest#testIfElseReturnsValue"`
Expected: PASS in both COMPILED and INTERPRETED modes.

- [ ] **Step 7: Run the full TCK to check for regressions**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"`
Expected: No new failures (some previously-skipped tests may now fail on secondary issues like imports or type resolution — that's expected and handled in later batches).

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/antlr4/ mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java
git commit -m "feat: extend mvelStart to accept bare block statements (#544)

Add blockStatement+ EOF as third alternative in the mvelStart grammar
rule. Update visitMvelStart to iterate bare block statements and return
the last value. This enables INTERPRETED mode to parse and evaluate
multi-statement expressions without braces.

Refs #544"
```

### Task 2: Remove all block-related assumeTrue skips and fix surfacing issues

**Files:**
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java` (lines 613-897)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/FunctionTest.java` (lines 74-175)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java` (lines 485-1414)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/PropertyAccessTest.java` (lines 570-609)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/StringTest.java` (lines 156-442)
- Possibly modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` (if visitor bugs surface)

**Interfaces:**
- Consumes: Task 1's grammar fix
- Produces: All block-related `assumeTrue` skips removed; any latent visitor bugs fixed

- [ ] **Step 1: Remove all INTERPRETED block-related assumeTrue skips**

Remove every `assumeTrue(mode != ExecutionMode.INTERPRETED, ...)` line where the message mentions "block", "var/return", "if/return", "for/return", "while/return", "do/while/return", "try/catch/return". These are across `ControlFlowTest`, `FunctionTest`, `CollectionTest`, `PropertyAccessTest`, and `StringTest`.

Do NOT remove skips for other categories (shift operators, power operator, escape sequences, cast annotation, static method, array .length, 2D arrays, imports, nested method, null argument, enum constant, iterator chaining, cast on raw Map).

- [ ] **Step 2: Run the full TCK suite**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"`

Categorize results:
- Tests that now PASS: block parsing fix was sufficient
- Tests that now FAIL: surface a visitor bug or a dependency on another category (#543 imports, #540 cast annotation, etc.)

- [ ] **Step 3: Fix any surfacing visitor bugs**

For each failure that is genuinely a block visitor bug (not an import/type/operator issue), fix the visitor code. Common candidates:
- `visitStatement` missing a case
- `visitLocalVariableDeclaration` type resolution issues
- `ReturnValue` / `BreakSignal` / `ContinueSignal` not caught correctly

If a failure is actually caused by another category (imports, cast annotation, etc.), re-add the `assumeTrue` skip with a message referencing the correct issue number, e.g.:
```java
Assumptions.assumeTrue(mode != ExecutionMode.INTERPRETED, "Requires #543 import resolution");
```

- [ ] **Step 4: Run full TCK again to confirm**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"`
Expected: No new failures. Skip count reduced by the number of pure-block tests.

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/tck/ mvel3-core/src/main/java/org/mvel3/interpreter/
git commit -m "feat: remove block-related INTERPRETED skips, fix surfacing visitor bugs (#544)

Remove all assumeTrue skips for block statements in INTERPRETED mode.
Fix any visitor bugs that surface now that blocks parse correctly.
Re-tag remaining failures to their actual root cause issues.

Refs #544"
```

---

## Batch 2: Import/type resolution (#543)

After blocks work, the import tests that were double-counted (block + import) now reveal their true failure: wildcard import resolution.

### Task 3: Implement wildcard import resolution in EvalContext

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/EvalContext.java:65-85`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ImportTest.java` (lines 87-384)

**Interfaces:**
- Consumes: `EvalContext.resolveClass(String simpleName)` existing method
- Produces: `resolveClass` now handles wildcard imports (`java.util.*`)

- [ ] **Step 1: Remove import-related assumeTrue skips**

Remove all `assumeTrue(mode != ExecutionMode.INTERPRETED, "INTERPRETED mode limitation")` lines from `ImportTest.java`.

- [ ] **Step 2: Run ImportTest to see which tests fail**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ImportTest"`
Expected: Failures on wildcard import tests.

- [ ] **Step 3: Implement wildcard import resolution**

In `EvalContext.java`, modify `resolveClass` (lines 65-85). After the exact import match loop, add wildcard resolution:

```java
public Class<?> resolveClass(String simpleName) {
    Class<?> primitive = resolvePrimitive(simpleName);
    if (primitive != null) {return primitive;}
    try {
        return Class.forName("java.lang." + simpleName);
    } catch (ClassNotFoundException ignored) {
    }
    for (String imp : imports) {
        if (imp.endsWith("." + simpleName)) {
            try {
                return Class.forName(imp);
            } catch (ClassNotFoundException ignored) {
            }
        }
        if (imp.endsWith(".*")) {
            String packagePrefix = imp.substring(0, imp.length() - 1);
            try {
                return Class.forName(packagePrefix + simpleName);
            } catch (ClassNotFoundException ignored) {
            }
        }
    }
    try {
        return Class.forName(simpleName);
    } catch (ClassNotFoundException e) {
        throw new IllegalArgumentException("Cannot resolve type: " + simpleName);
    }
}
```

- [ ] **Step 4: Run ImportTest to verify**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ImportTest"`
Expected: All previously-skipped import tests now pass.

- [ ] **Step 5: Run full TCK for regressions**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"`
Expected: No new failures. Import-related skip count reduced.

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/EvalContext.java mvel3-core/src/test/java/org/mvel3/tck/ImportTest.java
git commit -m "feat: implement wildcard import resolution in interpreter (#543)

Extend EvalContext.resolveClass to try Class.forName(packagePrefix +
simpleName) for wildcard imports (e.g. java.util.*). Remove all
import-related assumeTrue skips from ImportTest.

Closes #543"
```

---

## Batch 3: Easy operator and literal gaps (#536, #537, #538, #539)

Four independent, surgical fixes. Each is small enough to group in one batch.

### Task 4: Add shift operators to interpreter (#536)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:206-221`
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/ArithmeticOps.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java` (lines 1231-1273)

**Interfaces:**
- Consumes: `visitBinaryOperatorExpression` switch statement, `ArithmeticOps` utility class
- Produces: `<<`, `>>`, `>>>` operators work in INTERPRETED mode

- [ ] **Step 1: Remove shift operator assumeTrue skips**

Remove all 6 `assumeTrue` lines from `OperatorTest.java` (lines 1231, 1238, 1252, 1259, 1266, 1273).

- [ ] **Step 2: Run shift operator tests to confirm failure**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.OperatorTest#testLeftShift+testRightShift+testUnsignedRightShift+testLeftShiftWithVariable+testRightShiftWithVariable+testUnsignedRightShiftWithVariable"`
Expected: FAIL with "Unsupported operator".

- [ ] **Step 3: Add shift methods to ArithmeticOps**

Add these methods to `ArithmeticOps.java` after the existing `modulo` method (after line 45):

```java
public static Object shiftLeft(Object left, Object right) {
    if (left instanceof Integer l && right instanceof Integer r) return l << r;
    return ((Number) left).longValue() << ((Number) right).intValue();
}

public static Object shiftRight(Object left, Object right) {
    if (left instanceof Integer l && right instanceof Integer r) return l >> r;
    return ((Number) left).longValue() >> ((Number) right).intValue();
}

public static Object unsignedShiftRight(Object left, Object right) {
    if (left instanceof Integer l && right instanceof Integer r) return l >>> r;
    return ((Number) left).longValue() >>> ((Number) right).intValue();
}
```

- [ ] **Step 4: Add shift cases to visitBinaryOperatorExpression**

In `Mvel3InterpreterVisitor.java`, the shift operators are parsed as separate tokens (`'<' '<'` becomes `"<<"` via `ctx.getChild(1).getText()`). Add cases to the switch at line 206:

```java
case "<<" -> ArithmeticOps.shiftLeft(left, right);
case ">>" -> ArithmeticOps.shiftRight(left, right);
case ">>>" -> ArithmeticOps.unsignedShiftRight(left, right);
```

Add these before the `default` case (line 221).

- [ ] **Step 5: Run shift operator tests to verify**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.OperatorTest#testLeftShift+testRightShift+testUnsignedRightShift+testLeftShiftWithVariable+testRightShiftWithVariable+testUnsignedRightShiftWithVariable"`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/ mvel3-core/src/test/java/org/mvel3/tck/OperatorTest.java
git commit -m "feat: add shift operators to interpreter (#536)

Add <<, >>, >>> cases to visitBinaryOperatorExpression and
corresponding shiftLeft/shiftRight/unsignedShiftRight methods
to ArithmeticOps.

Closes #536"
```

### Task 5: Add power operator to interpreter (#537)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` (add `visitPowerExpression`)
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/ArithmeticOps.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java` (lines 429-568)

**Interfaces:**
- Consumes: `PowerExpression` grammar rule (Mvel3Parser.g4:119)
- Produces: `visitPowerExpression` visitor method, `ArithmeticOps.pow`

- [ ] **Step 1: Remove power operator assumeTrue skips**

Remove all 8 `assumeTrue` lines from `ArithmeticTest.java` (lines 429, 497, 509, 528, 535, 542, 561, 568).

- [ ] **Step 2: Run power operator tests to confirm failure**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ArithmeticTest#testPower*"`
Expected: FAIL (visitor returns null for `PowerExpression`).

- [ ] **Step 3: Add pow method to ArithmeticOps**

Add after the shift methods:

```java
public static Object pow(Object base, Object exponent) {
    double result = Math.pow(((Number) base).doubleValue(), ((Number) exponent).doubleValue());
    if (base instanceof Integer && exponent instanceof Integer && result == (int) result) {
        return (int) result;
    }
    return result;
}
```

- [ ] **Step 4: Add visitPowerExpression to the visitor**

Add a new method to `Mvel3InterpreterVisitor.java` after `visitBinaryOperatorExpression` (after line 230):

```java
@Override
public Object visitPowerExpression(Mvel3Parser.PowerExpressionContext ctx) {
    Object base = visit(ctx.expression(0));
    Object exponent = visit(ctx.expression(1));
    return ArithmeticOps.pow(base, exponent);
}
```

- [ ] **Step 5: Run power operator tests to verify**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ArithmeticTest#testPower*"`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/ mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java
git commit -m "feat: add power operator (**) to interpreter (#537)

Add visitPowerExpression to visitor and ArithmeticOps.pow using
Math.pow with integer result preservation.

Closes #537"
```

### Task 6: Implement escape sequence handling (#538)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:1056-1082`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/StringTest.java` (lines 104-125)

**Interfaces:**
- Consumes: `unescapeJavaString(String s)` private method
- Produces: `unescapeJavaString` now handles octal (`\0`-`\377`) and unicode (`\uXXXX`) escapes

- [ ] **Step 1: Remove escape sequence assumeTrue skips**

Remove all 4 `assumeTrue` lines from `StringTest.java` (lines 104, 111, 118, 125).

- [ ] **Step 2: Run escape sequence tests to confirm failure**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.StringTest#testOctalEscape*+testUnicodeEscape*"`
Expected: FAIL (escapes not processed).

- [ ] **Step 3: Extend unescapeJavaString**

In `Mvel3InterpreterVisitor.java`, replace the `default` branch of the switch in `unescapeJavaString` (lines 1072-1075):

```java
default -> {
    if (next >= '0' && next <= '7') {
        StringBuilder octal = new StringBuilder();
        octal.append(next);
        for (int j = 0; j < 2 && i + 1 < s.length(); j++) {
            char peek = s.charAt(i + 1);
            if (peek >= '0' && peek <= '7') {
                octal.append(peek);
                i++;
            } else {
                break;
            }
        }
        int value = Integer.parseInt(octal.toString(), 8);
        if (value > 0377) {
            sb.append('\\');
            sb.append(octal);
        } else {
            sb.append((char) value);
        }
    } else if (next == 'u' && i + 4 < s.length()) {
        String hex = s.substring(i + 1, i + 5);
        try {
            sb.append((char) Integer.parseInt(hex, 16));
            i += 4;
        } catch (NumberFormatException e) {
            sb.append('\\');
            sb.append(next);
        }
    } else {
        sb.append('\\');
        sb.append(next);
    }
}
```

- [ ] **Step 4: Run escape sequence tests to verify**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.StringTest#testOctalEscape*+testUnicodeEscape*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java mvel3-core/src/test/java/org/mvel3/tck/StringTest.java
git commit -m "feat: add octal and unicode escape handling to interpreter (#538)

Extend unescapeJavaString to handle \\0-\\377 octal sequences and
\\uXXXX unicode escapes.

Closes #538"
```

### Task 7: Array .length and 2D array creation (#539)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/ReflectivePropertyResolver.java:35-48`
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:650-659`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/PropertyAccessTest.java` (lines 550, 557)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java` (lines 513, 1164, 1172)

**Interfaces:**
- Consumes: `ReflectivePropertyResolver.buildAccessor`, `visitObjectCreationExpression`
- Produces: `.length` works on arrays, 2D array initializers handled recursively

- [ ] **Step 1: Remove array-related assumeTrue skips**

Remove these `assumeTrue` lines:
- `PropertyAccessTest.java` lines 550, 557 (`.length on arrays`)
- `CollectionTest.java` lines 1164, 1172 (`2D array creation`)
- `CollectionTest.java` line 513 (`.length on arrays`)

- [ ] **Step 2: Run array tests to confirm failure**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.PropertyAccessTest#testArrayLength*+org.mvel3.tck.CollectionTest#test2DArray*+org.mvel3.tck.CollectionTest#testArrayLength*"`
Expected: FAIL.

- [ ] **Step 3: Add array .length handling to ReflectivePropertyResolver**

In `ReflectivePropertyResolver.java`, add an array check at the start of `buildAccessor` (line 35), before the capitalized getter logic:

```java
private static Accessor buildAccessor(Class<?> clazz, String name) {
    if ("length".equals(name) && clazz.isArray()) {
        return target -> java.lang.reflect.Array.getLength(target);
    }
    String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
    // ... rest of method unchanged
```

- [ ] **Step 4: Add recursive 2D array handling to visitObjectCreationExpression**

In `Mvel3InterpreterVisitor.java`, modify the array initializer loop (lines 650-659). Replace:

```java
if (acr.arrayInitializer() != null) {
    java.util.List<Object> values = new java.util.ArrayList<>();
    for (Mvel3Parser.VariableInitializerContext vi : acr.arrayInitializer().variableInitializer()) {
        values.add(visit(vi.expression()));
    }
```

With:

```java
if (acr.arrayInitializer() != null) {
    java.util.List<Object> values = new java.util.ArrayList<>();
    for (Mvel3Parser.VariableInitializerContext vi : acr.arrayInitializer().variableInitializer()) {
        if (vi.arrayInitializer() != null) {
            values.add(visitArrayInitializer(componentType.getComponentType(), vi.arrayInitializer()));
        } else {
            values.add(visit(vi.expression()));
        }
    }
```

Add a helper method:

```java
private Object visitArrayInitializer(Class<?> componentType, Mvel3Parser.ArrayInitializerContext init) {
    java.util.List<Object> values = new java.util.ArrayList<>();
    for (Mvel3Parser.VariableInitializerContext vi : init.variableInitializer()) {
        if (vi.arrayInitializer() != null) {
            values.add(visitArrayInitializer(componentType.getComponentType(), vi.arrayInitializer()));
        } else {
            values.add(visit(vi.expression()));
        }
    }
    Object array = java.lang.reflect.Array.newInstance(componentType, values.size());
    for (int i = 0; i < values.size(); i++) {
        java.lang.reflect.Array.set(array, i, coerceArrayElement(componentType, values.get(i)));
    }
    return array;
}
```

- [ ] **Step 5: Run array tests to verify**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.PropertyAccessTest#testArrayLength*+org.mvel3.tck.CollectionTest#test2DArray*+org.mvel3.tck.CollectionTest#testArrayLength*"`
Expected: PASS.

- [ ] **Step 6: Run full TCK for regressions**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"`
Expected: No new failures.

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/ mvel3-core/src/test/java/org/mvel3/tck/
git commit -m "feat: add array .length and 2D array support to interpreter (#539)

Add array isArray() check in ReflectivePropertyResolver for .length
access. Add recursive arrayInitializer handling in
visitObjectCreationExpression for multi-dimensional arrays.

Closes #539"
```

---

## Batch 4: Medium interpreter gaps (#540, #541, #542)

### Task 8: Implement #type# cast annotation (#540)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` (add `visitInlineCastExpression`)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java` (lines 374, 940)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ControlFlowTest.java` (lines 506, 543, 784)

**Interfaces:**
- Consumes: `InlineCastExpression` grammar rule (Mvel3Parser.g4:84), `EvalContext.resolveClass`
- Produces: `visitInlineCastExpression` visitor method

- [ ] **Step 1: Remove cast annotation assumeTrue skips**

Remove `assumeTrue` lines referencing "cast annotation" or "#type#":
- `ArithmeticTest.java` lines 374, 940
- `ControlFlowTest.java` lines 506, 543, 784

- [ ] **Step 2: Run cast annotation tests to confirm failure**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ArithmeticTest#testCastAnnotation*+org.mvel3.tck.ControlFlowTest#testCastAnnotation*"`
Expected: FAIL.

- [ ] **Step 3: Add visitInlineCastExpression**

The grammar rule is: `expression HASH typeType HASH (identifier arguments? | '[' expression ']')?`

This means `value#int#` casts `value` to `int`, and `value#int#.method()` or `value#int#[index]` can chain.

Add to `Mvel3InterpreterVisitor.java` after `visitCastExpression` (after line 398):

```java
@Override
public Object visitInlineCastExpression(Mvel3Parser.InlineCastExpressionContext ctx) {
    Object value = visit(ctx.expression(0));
    String typeName = ctx.typeType().getText();
    Class<?> targetType = evalContext.resolveClass(typeName);

    Object cast = coerceTo(value, targetType);

    if (ctx.identifier() != null) {
        String memberName = ctx.identifier().getText();
        if (ctx.arguments() != null) {
            Object[] args = evaluateArguments(ctx.arguments());
            return MethodInvoker.invoke(cast, memberName, args);
        }
        return resolveProperty(cast, memberName, ctx);
    }
    if (ctx.expression().size() > 1) {
        Object index = visit(ctx.expression(1));
        if (cast instanceof java.util.List<?> list) {
            return list.get(((Number) index).intValue());
        }
        if (cast instanceof Map<?,?> map) {
            return map.get(index);
        }
        if (cast.getClass().isArray()) {
            return java.lang.reflect.Array.get(cast, ((Number) index).intValue());
        }
    }
    return cast;
}

private static Object coerceTo(Object value, Class<?> targetType) {
    if (value == null || targetType.isInstance(value)) return value;
    if (value instanceof Number num) {
        if (targetType == int.class || targetType == Integer.class) return num.intValue();
        if (targetType == long.class || targetType == Long.class) return num.longValue();
        if (targetType == double.class || targetType == Double.class) return num.doubleValue();
        if (targetType == float.class || targetType == Float.class) return num.floatValue();
        if (targetType == short.class || targetType == Short.class) return num.shortValue();
        if (targetType == byte.class || targetType == Byte.class) return num.byteValue();
    }
    return targetType.cast(value);
}
```

- [ ] **Step 4: Run cast annotation tests to verify**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ArithmeticTest#testCastAnnotation*+org.mvel3.tck.ControlFlowTest#testCastAnnotation*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java mvel3-core/src/test/java/org/mvel3/tck/
git commit -m "feat: add #type# cast annotation to interpreter (#540)

Add visitInlineCastExpression with numeric coercion and member
access chaining after cast.

Closes #540"
```

### Task 9: Fix static method resolution (#541)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:412-484`
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java` (lines 779, 886, 984, 1009)

**Interfaces:**
- Consumes: `visitMemberReferenceExpression`, `resolveTarget`, `dispatchStatic`
- Produces: Static method calls like `Math.sin(1)` work correctly

- [ ] **Step 1: Remove static method assumeTrue skips**

Remove `assumeTrue` lines from `ArithmeticTest.java` (lines 779, 886, 984, 1009).

- [ ] **Step 2: Run static method tests to confirm failure**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ArithmeticTest#testStaticMethod*"`
Expected: FAIL.

- [ ] **Step 3: Investigate and fix the resolution path**

The existing `resolveTarget` (line 427) already tries `evalContext.resolveClass(name)` and `dispatchStatic` (line 464) already handles `ctx.methodCall()`. The issue may be in how the identifier is extracted or how `java.lang.Math` is resolved.

Debug by reading the actual test expressions and tracing through the visitor. The fix depends on what specifically fails — it may be:
- `resolveClass("Math")` failing (needs `java.lang.Math` auto-import — already in `resolveClass` via `Class.forName("java.lang." + simpleName)`)
- Member access chain not reaching `dispatchStatic`
- Argument type coercion in `MethodInvoker.invokeStatic`

Apply the minimal fix to make the resolution path work. If `Math` already resolves (it should via `java.lang.` prefix), the issue is likely downstream in method dispatch.

- [ ] **Step 4: Run static method tests to verify**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.ArithmeticTest#testStaticMethod*"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/ mvel3-core/src/test/java/org/mvel3/tck/ArithmeticTest.java
git commit -m "feat: fix static method resolution in interpreter (#541)

Fix the member access chain to correctly dispatch static methods
when the target resolves to a Class<?>.

Closes #541"
```

### Task 10: Fix cast/null arg/nested method gaps (#542)

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/MethodInvoker.java` (if null arg handling needed)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/PropertyAccessTest.java` (lines 350, 375, 383, 402, 409)
- Modify: `mvel3-core/src/test/java/org/mvel3/tck/CollectionTest.java` (lines 1002, 1043)

**Interfaces:**
- Consumes: `visitCastExpression`, `MethodInvoker`, `visitSquareBracketExpression`
- Produces: Three sub-fixes: cast+access chaining, null arg method dispatch, nested method in map index

- [ ] **Step 1: Remove all #542-related assumeTrue skips**

Remove:
- `PropertyAccessTest.java` lines 350, 402, 409 ("cannot resolve cast on raw Map value")
- `PropertyAccessTest.java` lines 375, 383 ("cannot resolve method with null argument")
- `CollectionTest.java` lines 1002, 1043 ("cannot resolve nested method call in map index")

- [ ] **Step 2: Run affected tests to categorize failures**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.PropertyAccessTest#testCastOnMap*+testNullArg*+org.mvel3.tck.CollectionTest#testNestedMethodInMapIndex*"`
Expected: FAIL — categorize each failure.

- [ ] **Step 3: Fix cast+access chaining**

The expression `((Foo) funMap["foo"]).happy()` requires the cast result to flow into member access. Check if `visitCastExpression` returns the cast object correctly and whether the parent expression chain picks it up. The fix may be in how the ANTLR4 parse tree nests cast-then-member-access.

- [ ] **Step 4: Fix null argument method dispatch**

For `base.readBack(null)`: check how `null` is passed to `MethodInvoker.invoke`. The `evaluateArguments` method should return `null` elements. The issue may be in `MethodInvoker.findMethod` where `null.getClass()` would NPE. Fix: treat null args as `Object.class` during method lookup.

In `MethodInvoker.java`, find the method lookup logic and handle null arguments:

```java
Class<?>[] argTypes = new Class<?>[args.length];
for (int i = 0; i < args.length; i++) {
    argTypes[i] = args[i] != null ? args[i].getClass() : Object.class;
}
```

- [ ] **Step 5: Fix nested method in map index**

For `base.map[base.aMethod(1)]`: the `visitSquareBracketExpression` should evaluate `base.aMethod(1)` as the index expression. Check if the inner expression is visited correctly. The fix may be in how nested member access chains are resolved inside square brackets.

- [ ] **Step 6: Run all affected tests to verify**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.PropertyAccessTest#testCastOnMap*+testNullArg*+org.mvel3.tck.CollectionTest#testNestedMethodInMapIndex*"`
Expected: PASS.

- [ ] **Step 7: Run full TCK for final regression check**

Run: `mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"`
Expected: All previously-skipped INTERPRETED tests now pass. Zero INTERPRETED-mode `assumeTrue` skips remain (excluding any that are genuinely out-of-scope for this epic, like enum constants or iterator chaining if they were deferred).

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/ mvel3-core/src/test/java/org/mvel3/tck/
git commit -m "feat: fix cast/null-arg/nested-method gaps in interpreter (#542)

Fix three independent interpreter gaps: cast result chaining into
member access, null argument handling in method dispatch, and nested
method call evaluation in map index expressions.

Closes #542"
```

---

## References

- [2026-12-06-interpreted-mode-gaps-design.md] — design spec this plan implements
- `Mvel3Parser.g4:13-16` — mvelStart grammar rule
- `Mvel3Parser.g4:84` — InlineCastExpression grammar rule
- `Mvel3Parser.g4:119` — PowerExpression grammar rule
- `Mvel3Parser.g4:125` — shift operator grammar rule
- `Mvel3InterpreterVisitor.java:35-47` — visitMvelStart
- `Mvel3InterpreterVisitor.java:190-230` — visitBinaryOperatorExpression
- `Mvel3InterpreterVisitor.java:412-484` — visitMemberReferenceExpression + dispatch chain
- `Mvel3InterpreterVisitor.java:634-667` — visitObjectCreationExpression
- `Mvel3InterpreterVisitor.java:1056-1082` — unescapeJavaString
- `ArithmeticOps.java:9-45` — existing arithmetic methods
- `EvalContext.java:65-85` — resolveClass
- `ReflectivePropertyResolver.java:35-48` — buildAccessor
- `InterpretedEvaluator.java:21-25` — parse routing
- GitHub #534 — TCK reorganization
- GitHub #493 — declaration-aware type resolution
- GitHub #535 — parent epic
- GitHub #536-#544 — child issues
