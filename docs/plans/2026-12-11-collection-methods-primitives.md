# Collection Methods on Primitives Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-623-collection-methods-primitives/2026-12-11-collection-methods-primitives-design.md`
**Focal issue:** #623 — Collection methods on primitives without autoboxing
**Issue group:** #623

**Goal:** Enable calling collection methods (`.filter()`, `.map()`, `.sum()`, etc.) on primitive arrays with zero autoboxing, and improve primitive value method dispatch to use static methods where available.

**Architecture:** Two changes in `MVELToJavaRewriter`'s `MethodCallExpr` handling. A new `PrimitiveArrayMethodRewriter` class handles array collection method → stream pipeline lowering. The existing `autoWrapPrimitiveWithMethod` branch gains a static-dispatch-first check before falling back to boxing.

**Tech Stack:** JavaParser AST manipulation, JavaParser symbol solver, Java primitive stream API (`IntStream`/`LongStream`/`DoubleStream`)

## Global Constraints

- JDK 17+ required (primitive streams available since JDK 8, no issue)
- No grammar changes — all rewriting is in the transpiler layer
- `javaparser-mvel` fork (`3.25.5-mvel3-1`) — use existing AST node types only
- Follow existing test patterns: `TranspilerTest.test(input, expected)` for transpiler checks

---

## Batch 1: PrimitiveArrayMethodRewriter — core stream lowering for int[]/long[]/double[]

### Task 1: Create PrimitiveArrayMethodRewriter with filter() support for int[]

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/transpiler/PrimitiveArrayMethodRewriter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:740-753`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `MVELToJavaRewriter` context (scope expression, method call, `TranspilerContext`)
- Produces: `PrimitiveArrayMethodRewriter.tryRewrite(MethodCallExpr methodCall, Expression scope, ResolvedType scopeType, TranspilerContext context)` — returns `Optional<Expression>`. Empty if the method is not a recognized collection method.

- [ ] **Step 1: Write failing transpiler test for int[].filter()**

Add to `MVELTranspilerTest.java` after the `#622` section:

```java
// === #623: Collection methods on primitive arrays ===

@Test
void testIntArrayFilter() {
    test("int[] a = [1, 2, 3, 4, 5]; int[] b = a.filter(x -> x > 3);",
         "int[] a = new int[] { 1, 2, 3, 4, 5 };\nint[] b = java.util.Arrays.stream(a).filter(x -> x > 3).toArray();");
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testIntArrayFilter`
Expected: FAIL — the rewriter doesn't know about `.filter()` on arrays

- [ ] **Step 3: Create PrimitiveArrayMethodRewriter class**

Create `mvel3-core/src/main/java/org/mvel3/transpiler/PrimitiveArrayMethodRewriter.java`:

```java
package org.mvel3.transpiler;

import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.resolution.types.ResolvedArrayType;
import com.github.javaparser.resolution.types.ResolvedPrimitiveType;
import com.github.javaparser.resolution.types.ResolvedType;
import org.mvel3.transpiler.context.TranspilerContext;

import java.util.Optional;
import java.util.Set;

public class PrimitiveArrayMethodRewriter {

    private static final Set<String> TRANSFORM_METHODS = Set.of("filter", "map", "sorted", "distinct");
    private static final Set<String> SCALAR_TERMINAL_METHODS = Set.of("sum", "count", "reduce");
    private static final Set<String> OPTIONAL_TERMINAL_METHODS = Set.of("min", "max", "average");
    private static final Set<String> PREDICATE_METHODS = Set.of("anyMatch", "allMatch", "noneMatch");
    private static final Set<String> VOID_METHODS = Set.of("forEach");

    public static Optional<Expression> tryRewrite(MethodCallExpr methodCall, Expression scope,
                                                   ResolvedType scopeType, TranspilerContext context) {
        if (!scopeType.isArray()) {
            return Optional.empty();
        }
        ResolvedType componentType = scopeType.asArrayType().getComponentType();
        if (!componentType.isPrimitive()) {
            return Optional.empty();
        }

        String methodName = methodCall.getNameAsString();
        if (!isRecognizedMethod(methodName)) {
            return Optional.empty();
        }

        Expression streamExpr = wrapInStream(scope.clone(), componentType.asPrimitive());
        MethodCallExpr streamCall = new MethodCallExpr(streamExpr, methodName);
        methodCall.getArguments().forEach(arg -> streamCall.addArgument(arg.clone()));

        if (TRANSFORM_METHODS.contains(methodName)) {
            MethodCallExpr toArray = new MethodCallExpr(streamCall, "toArray");
            addStreamImport(context, componentType.asPrimitive());
            return Optional.of(toArray);
        } else if (OPTIONAL_TERMINAL_METHODS.contains(methodName)) {
            MethodCallExpr unwrap = new MethodCallExpr(streamCall, "orElseThrow");
            addStreamImport(context, componentType.asPrimitive());
            return Optional.of(unwrap);
        } else {
            addStreamImport(context, componentType.asPrimitive());
            return Optional.of(streamCall);
        }
    }

    private static boolean isRecognizedMethod(String name) {
        return TRANSFORM_METHODS.contains(name)
                || SCALAR_TERMINAL_METHODS.contains(name)
                || OPTIONAL_TERMINAL_METHODS.contains(name)
                || PREDICATE_METHODS.contains(name)
                || VOID_METHODS.contains(name);
    }

    static Expression wrapInStream(Expression arrayExpr, ResolvedPrimitiveType primitiveType) {
        switch (primitiveType) {
            case INT, LONG, DOUBLE:
                return new MethodCallExpr(new NameExpr("java.util.Arrays"), "stream",
                        new NodeList<>(arrayExpr));
            case BYTE, SHORT, CHAR:
                return wrapViaIntStreamRange(arrayExpr, "map");
            case FLOAT:
                return wrapViaIntStreamRange(arrayExpr, "mapToDouble");
            default:
                throw new IllegalArgumentException("Unsupported primitive array type: " + primitiveType);
        }
    }

    private static Expression wrapViaIntStreamRange(Expression arrayExpr, String mapMethod) {
        MethodCallExpr length = new MethodCallExpr(arrayExpr.clone(), "length");
        // This is a FieldAccessExpr, not a MethodCallExpr — fix below
        com.github.javaparser.ast.expr.FieldAccessExpr lengthField =
                new com.github.javaparser.ast.expr.FieldAccessExpr(arrayExpr.clone(), "length");
        MethodCallExpr range = new MethodCallExpr(new NameExpr("java.util.stream.IntStream"), "range",
                new NodeList<>(new com.github.javaparser.ast.expr.IntegerLiteralExpr("0"), lengthField));
        com.github.javaparser.ast.expr.LambdaExpr lambda = new com.github.javaparser.ast.expr.LambdaExpr(
                new com.github.javaparser.ast.body.Parameter(
                        new com.github.javaparser.ast.type.UnknownType(), "i__"),
                new com.github.javaparser.ast.expr.ArrayAccessExpr(arrayExpr.clone(),
                        new NameExpr("i__")));
        lambda.setEnclosingParameters(false);
        return new MethodCallExpr(range, mapMethod, new NodeList<>(lambda));
    }

    private static void addStreamImport(TranspilerContext context, ResolvedPrimitiveType type) {
        if (context.getUnit() != null) {
            context.getUnit().addImport("java.util.Arrays");
        }
    }
}
```

- [ ] **Step 4: Wire PrimitiveArrayMethodRewriter into MVELToJavaRewriter**

In `MVELToJavaRewriter.java`, replace the primitive boxing block at lines 740-753 with:

```java
try {
    ResolvedType scopeType = scope.calculateResolvedType();

    if (scopeType.isArray() && scopeType.asArrayType().getComponentType().isPrimitive()) {
        Optional<Expression> rewritten = PrimitiveArrayMethodRewriter.tryRewrite(
                methodCall, scope, scopeType, context);
        if (rewritten.isPresent()) {
            methodCall.replace(rewritten.get());
            break;
        }
    }

    if (languageFeatures.autoWrapPrimitiveWithMethod && scopeType.isPrimitive()) {
        MethodCallExpr wrapperMethodCall = new MethodCallExpr(new NameExpr(scopeType.asPrimitive().getBoxTypeClass().getSimpleName()),
                                                              "valueOf");
        methodCall.removeScope();
        methodCall.setScope(wrapperMethodCall);

        wrapperMethodCall.addArgument(scope);
    }
} catch (RuntimeException e) {
    // FQCN scope, unresolvable method reference, or type inference failure — leave as-is for javac
}
```

- [ ] **Step 5: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testIntArrayFilter`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/PrimitiveArrayMethodRewriter.java
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java
git add mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java
git commit -m "feat(#623): PrimitiveArrayMethodRewriter with int[].filter() support

Refs #623"
```

### Task 2: Add remaining collection methods for int[]/long[]/double[]

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/PrimitiveArrayMethodRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `PrimitiveArrayMethodRewriter.tryRewrite()` from Task 1
- Produces: same interface, expanded method set

- [ ] **Step 1: Write failing tests for map, sum, forEach, min, max, average, count, sorted, distinct, reduce, anyMatch, allMatch, noneMatch on int[]**

Add to `MVELTranspilerTest.java`:

```java
@Test
void testIntArrayMap() {
    test("int[] a = [1, 2, 3]; int[] b = a.map(x -> x * 2);",
         "int[] a = new int[] { 1, 2, 3 };\nint[] b = java.util.Arrays.stream(a).map(x -> x * 2).toArray();");
}

@Test
void testIntArraySum() {
    test("int[] a = [1, 2, 3]; int b = a.sum();",
         "int[] a = new int[] { 1, 2, 3 };\nint b = java.util.Arrays.stream(a).sum();");
}

@Test
void testIntArrayForEach() {
    test("int[] a = [1, 2, 3]; a.forEach(x -> System.out.println(x));",
         "int[] a = new int[] { 1, 2, 3 };\njava.util.Arrays.stream(a).forEach(x -> System.out.println(x));");
}

@Test
void testIntArrayMin() {
    test("int[] a = [1, 2, 3]; int b = a.min();",
         "int[] a = new int[] { 1, 2, 3 };\nint b = java.util.Arrays.stream(a).min().orElseThrow();");
}

@Test
void testIntArrayMax() {
    test("int[] a = [1, 2, 3]; int b = a.max();",
         "int[] a = new int[] { 1, 2, 3 };\nint b = java.util.Arrays.stream(a).max().orElseThrow();");
}

@Test
void testIntArrayAverage() {
    test("int[] a = [1, 2, 3]; double b = a.average();",
         "int[] a = new int[] { 1, 2, 3 };\ndouble b = java.util.Arrays.stream(a).average().orElseThrow();");
}

@Test
void testIntArrayCount() {
    test("int[] a = [1, 2, 3]; long b = a.count();",
         "int[] a = new int[] { 1, 2, 3 };\nlong b = java.util.Arrays.stream(a).count();");
}

@Test
void testIntArraySorted() {
    test("int[] a = [3, 1, 2]; int[] b = a.sorted();",
         "int[] a = new int[] { 3, 1, 2 };\nint[] b = java.util.Arrays.stream(a).sorted().toArray();");
}

@Test
void testIntArrayDistinct() {
    test("int[] a = [1, 1, 2]; int[] b = a.distinct();",
         "int[] a = new int[] { 1, 1, 2 };\nint[] b = java.util.Arrays.stream(a).distinct().toArray();");
}

@Test
void testIntArrayReduce() {
    test("int[] a = [1, 2, 3]; int b = a.reduce(0, (x, y) -> x + y);",
         "int[] a = new int[] { 1, 2, 3 };\nint b = java.util.Arrays.stream(a).reduce(0, (x, y) -> x + y);");
}

@Test
void testIntArrayAnyMatch() {
    test("int[] a = [1, 2, 3]; boolean b = a.anyMatch(x -> x > 2);",
         "int[] a = new int[] { 1, 2, 3 };\nboolean b = java.util.Arrays.stream(a).anyMatch(x -> x > 2);");
}

@Test
void testIntArrayAllMatch() {
    test("int[] a = [1, 2, 3]; boolean b = a.allMatch(x -> x > 0);",
         "int[] a = new int[] { 1, 2, 3 };\nboolean b = java.util.Arrays.stream(a).allMatch(x -> x > 0);");
}

@Test
void testIntArrayNoneMatch() {
    test("int[] a = [1, 2, 3]; boolean b = a.noneMatch(x -> x < 0);",
         "int[] a = new int[] { 1, 2, 3 };\nboolean b = java.util.Arrays.stream(a).noneMatch(x -> x < 0);");
}

@Test
void testLongArraySum() {
    test("long[] a = new long[] {1L, 2L, 3L}; long b = a.sum();",
         "long[] a = new long[] { 1L, 2L, 3L };\nlong b = java.util.Arrays.stream(a).sum();");
}

@Test
void testDoubleArrayFilter() {
    test("double[] a = new double[] {1.0, 2.5, 3.7}; double[] b = a.filter(x -> x > 2.0);",
         "double[] a = new double[] { 1.0, 2.5, 3.7 };\ndouble[] b = java.util.Arrays.stream(a).filter(x -> x > 2.0).toArray();");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testIntArrayMap+testIntArraySum+testIntArrayForEach+testIntArrayMin+testIntArrayMax+testIntArrayAverage+testIntArrayCount+testIntArraySorted+testIntArrayDistinct+testIntArrayReduce+testIntArrayAnyMatch+testIntArrayAllMatch+testIntArrayNoneMatch+testLongArraySum+testDoubleArrayFilter`
Expected: FAIL for most (some may already pass from Task 1's implementation)

- [ ] **Step 3: Fix any failing tests**

The `PrimitiveArrayMethodRewriter` from Task 1 should already handle all these methods since the method sets are pre-defined. If any tests fail due to output formatting differences, adjust either the expected output or the rewriter to match. The common issue is whitespace — `TranspilerTest.verifyBodyWithBetterDiff` uses `isEqualToIgnoringWhitespace`.

- [ ] **Step 4: Run all tests to verify nothing is broken**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest`
Expected: ALL PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java
git commit -m "feat(#623): full collection method set for int[]/long[]/double[]

Refs #623"
```

### Task 3: Chain support — single stream pipeline

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/PrimitiveArrayMethodRewriter.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `PrimitiveArrayMethodRewriter.tryRewrite()` from Task 1
- Produces: `PrimitiveArrayMethodRewriter.isStreamExpression(Expression)` — returns `true` if the expression is a rewritten stream call (used to detect chains)

- [ ] **Step 1: Write failing test for chained filter+map**

```java
@Test
void testIntArrayFilterMapChain() {
    test("int[] a = [1, 2, 3, 4, 5]; int[] b = a.filter(x -> x > 2).map(x -> x * 10);",
         "int[] a = new int[] { 1, 2, 3, 4, 5 };\nint[] b = java.util.Arrays.stream(a).filter(x -> x > 2).map(x -> x * 10).toArray();");
}

@Test
void testIntArrayFilterSumChain() {
    test("int[] a = [1, 2, 3, 4, 5]; int b = a.filter(x -> x > 2).sum();",
         "int[] a = new int[] { 1, 2, 3, 4, 5 };\nint b = java.util.Arrays.stream(a).filter(x -> x > 2).sum();");
}

@Test
void testIntArrayFilterSortedMapChain() {
    test("int[] a = [3, 1, 4, 1, 5]; int[] b = a.filter(x -> x > 1).sorted().map(x -> x * 2);",
         "int[] a = new int[] { 3, 1, 4, 1, 5 };\nint[] b = java.util.Arrays.stream(a).filter(x -> x > 1).sorted().map(x -> x * 2).toArray();");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testIntArrayFilterMapChain+testIntArrayFilterSumChain+testIntArrayFilterSortedMapChain`
Expected: FAIL — currently each step materialises independently

- [ ] **Step 3: Implement chain detection**

The key insight: since `rewriteNode` processes bottom-up, the inner call (e.g., `a.filter(...)`) is rewritten first to `Arrays.stream(a).filter(...).toArray()`. When the outer call (`.map(...)`) runs, its scope is the already-rewritten expression.

Add to `PrimitiveArrayMethodRewriter`:

```java
static boolean isStreamExpression(Expression expr) {
    if (!(expr instanceof MethodCallExpr mce)) return false;
    String name = mce.getNameAsString();
    if (name.equals("toArray") || name.equals("orElseThrow")) {
        return mce.getScope().isPresent() && isStreamOperation(mce.getScope().get());
    }
    return isStreamOperation(expr);
}

private static boolean isStreamOperation(Expression expr) {
    if (!(expr instanceof MethodCallExpr mce)) return false;
    String name = mce.getNameAsString();
    return TRANSFORM_METHODS.contains(name) || SCALAR_TERMINAL_METHODS.contains(name)
            || OPTIONAL_TERMINAL_METHODS.contains(name) || PREDICATE_METHODS.contains(name)
            || VOID_METHODS.contains(name) || name.equals("stream") || name.equals("range");
}
```

Modify `tryRewrite` to handle the case where the scope is already a stream expression:

```java
if (isStreamExpression(scope)) {
    Expression streamExpr = unwrapTerminal(scope);
    MethodCallExpr streamCall = new MethodCallExpr(streamExpr, methodName);
    methodCall.getArguments().forEach(arg -> streamCall.addArgument(arg.clone()));
    // apply terminal as appropriate
    ...
    return Optional.of(result);
}
```

Where `unwrapTerminal` strips `.toArray()` or `.orElseThrow()` from a previously rewritten expression to allow chaining.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testIntArrayFilterMapChain+testIntArrayFilterSumChain+testIntArrayFilterSortedMapChain`
Expected: PASS

- [ ] **Step 5: Run full test suite to verify no regressions**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest`
Expected: ALL PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/PrimitiveArrayMethodRewriter.java
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java
git add mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java
git commit -m "feat(#623): chained stream pipeline — no intermediate materialisation

Refs #623"
```

## Batch 2: Widened primitive types and primitive value static dispatch

### Task 4: Widened primitive array types (byte[], short[], char[], float[])

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/PrimitiveArrayMethodRewriter.java`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `PrimitiveArrayMethodRewriter.wrapInStream()` from Task 1
- Produces: same interface, expanded type coverage

- [ ] **Step 1: Write failing tests for widened types**

```java
@Test
void testShortArrayFilter() {
    test("short[] a = new short[] {1, 2, 3, 4, 5}; int[] b = a.filter(x -> x > 3);",
         "short[] a = new short[] { 1, 2, 3, 4, 5 };\nint[] b = java.util.stream.IntStream.range(0, a.length).map(i__ -> a[i__]).filter(x -> x > 3).toArray();");
}

@Test
void testByteArraySum() {
    test("byte[] a = new byte[] {1, 2, 3}; int b = a.sum();",
         "byte[] a = new byte[] { 1, 2, 3 };\nint b = java.util.stream.IntStream.range(0, a.length).map(i__ -> a[i__]).sum();");
}

@Test
void testCharArrayFilter() {
    test("char[] a = new char[] {'a', 'b', 'c'}; int[] b = a.filter(x -> x > 'a');",
         "char[] a = new char[] { 'a', 'b', 'c' };\nint[] b = java.util.stream.IntStream.range(0, a.length).map(i__ -> a[i__]).filter(x -> x > 'a').toArray();");
}

@Test
void testFloatArrayFilter() {
    test("float[] a = new float[] {1.0f, 2.5f, 3.7f}; double[] b = a.filter(x -> x > 2.0);",
         "float[] a = new float[] { 1.0f, 2.5f, 3.7f };\ndouble[] b = java.util.stream.IntStream.range(0, a.length).mapToDouble(i__ -> a[i__]).filter(x -> x > 2.0).toArray();");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testShortArrayFilter+testByteArraySum+testCharArrayFilter+testFloatArrayFilter`
Expected: FAIL

- [ ] **Step 3: Verify wrapInStream handles widened types**

The `wrapInStream` method from Task 1 already has cases for `BYTE`, `SHORT`, `CHAR` → `IntStream.range` and `FLOAT` → `mapToDouble`. Verify these produce the correct output. If the generated variable name `i__` conflicts with user variables, the `VariableAnalyser` doesn't track type info so this is safe — but verify the lambda parameter uses `UnknownType` to avoid type resolution issues.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testShortArrayFilter+testByteArraySum+testCharArrayFilter+testFloatArrayFilter`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java
git commit -m "feat(#623): widened primitive array types (byte/short/char/float)

Refs #623"
```

### Task 5: Primitive value static dispatch

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:740-753`
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:2500-2510`
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: JavaParser symbol solver (`ResolvedReferenceTypeDeclaration.getAllMethods()`)
- Produces: `MVELToJavaRewriter.tryPrimitiveStaticDispatch(ResolvedPrimitiveType, MethodCallExpr, Expression)` — returns `Optional<Expression>`

- [ ] **Step 1: Write failing tests for primitive static dispatch**

```java
// === #623: Primitive value static dispatch ===

@Test
void testPrimitiveIntToString() {
    test(ctx -> ctx.addDeclaration("x", int.class),
         "x.toString();",
         "Integer.toString(x);");
}

@Test
void testPrimitiveIntHashCode() {
    test(ctx -> ctx.addDeclaration("x", int.class),
         "x.hashCode();",
         "Integer.hashCode(x);");
}

@Test
void testPrimitiveIntCompareTo() {
    test(ctx -> ctx.addDeclaration("x", int.class),
         "x.compareTo(10);",
         "Integer.compare(x, 10);");
}

@Test
void testPrimitiveDoubleToString() {
    test(ctx -> ctx.addDeclaration("x", double.class),
         "x.toString();",
         "Double.toString(x);");
}

@Test
void testPrimitiveIntByteValueFallsBackToBoxing() {
    test(ctx -> ctx.addDeclaration("x", int.class),
         "x.byteValue();",
         "Integer.valueOf(x).byteValue();");
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testPrimitiveIntToString+testPrimitiveIntHashCode+testPrimitiveIntCompareTo+testPrimitiveDoubleToString+testPrimitiveIntByteValueFallsBackToBoxing`
Expected: FAIL — currently all box via `Integer.valueOf(x).method()`

- [ ] **Step 3: Implement tryPrimitiveStaticDispatch**

Add a private method to `MVELToJavaRewriter`:

```java
private Optional<Expression> tryPrimitiveStaticDispatch(ResolvedPrimitiveType primitiveType,
                                                         MethodCallExpr methodCall,
                                                         Expression scope) {
    Class<?> wrapperClass = primitiveType.getBoxTypeClass();
    String methodName = methodCall.getNameAsString();

    // Special case: compareTo → compare
    String staticName = methodName.equals("compareTo") ? "compare" : methodName;

    ResolvedReferenceTypeDeclaration wrapperDecl;
    try {
        ResolvedType wrapperType = context.getFacade().getSymbolSolver()
                .classToResolvedType(wrapperClass);
        wrapperDecl = wrapperType.asReferenceType().getTypeDeclaration().get();
    } catch (Exception e) {
        return Optional.empty();
    }

    for (MethodUsage candidate : wrapperDecl.getAllMethods()) {
        if (!candidate.getName().equals(staticName)) continue;
        if (!candidate.getDeclaration().isStatic()) continue;
        if (candidate.getNoParams() != methodCall.getArguments().size() + 1) continue;

        ResolvedType firstParam = candidate.getParamType(0);
        if (firstParam.isPrimitive() && firstParam.asPrimitive() == primitiveType) {
            NodeList<Expression> args = new NodeList<>();
            args.add(scope.clone());
            methodCall.getArguments().forEach(a -> args.add(a.clone()));
            MethodCallExpr staticCall = new MethodCallExpr(
                    new NameExpr(wrapperClass.getSimpleName()), staticName, args);
            return Optional.of(staticCall);
        }
    }
    return Optional.empty();
}
```

- [ ] **Step 4: Wire into the MethodCallExpr handler**

Replace the primitive block in `rewriteNode` (the section modified in Task 1 Step 4) to try static dispatch before boxing:

```java
if (languageFeatures.autoWrapPrimitiveWithMethod && scopeType.isPrimitive()) {
    Optional<Expression> staticDispatch = tryPrimitiveStaticDispatch(
            scopeType.asPrimitive(), methodCall, scope);
    if (staticDispatch.isPresent()) {
        methodCall.replace(staticDispatch.get());
        break;
    }
    // Fall back to boxing
    MethodCallExpr wrapperMethodCall = new MethodCallExpr(
            new NameExpr(scopeType.asPrimitive().getBoxTypeClass().getSimpleName()), "valueOf");
    methodCall.removeScope();
    methodCall.setScope(wrapperMethodCall);
    wrapperMethodCall.addArgument(scope);
}
```

Also update the second `autoWrapPrimitiveWithMethod` usage at line ~2504 in `getMethod()` to try static dispatch first (same pattern).

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testPrimitiveIntToString+testPrimitiveIntHashCode+testPrimitiveIntCompareTo+testPrimitiveDoubleToString+testPrimitiveIntByteValueFallsBackToBoxing`
Expected: PASS

- [ ] **Step 6: Run full test suite to verify no regressions**

Run: `mvn test -pl mvel3-core`
Expected: ALL PASS (the existing boxing tests should continue to pass since methods without static equivalents still box)

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java
git add mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java
git commit -m "feat(#623): primitive value static dispatch — solver-driven

x.toString() → Integer.toString(x), x.compareTo(y) → Integer.compare(x, y)
Falls back to boxing for methods without static equivalents.

Refs #623"
```

## Batch 3: Compile-and-execute verification

### Task 6: E2E compile-and-execute tests

**Files:**
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java`

**Interfaces:**
- Consumes: `MVEL.map().out(Type.OBJECT).block(expr).compile()` and `evaluator.eval(vars)`

- [ ] **Step 1: Write E2E tests that compile and execute**

Add compile-and-execute tests using the `MVEL` builder API (following the pattern at `MVELTranspilerTest.java:1842`):

```java
// === #623: E2E compile-and-execute ===

@Test
void testIntArrayFilterCompileAndExecute() {
    Evaluator<Map<String, Object>, Void, Object> evaluator =
            new MVEL().compileMapBlock(
                    "int[] a = [1, 2, 3, 4, 5]; return a.filter(x -> x > 3);",
                    Object.class, java.util.Set.of(), Map.of());
    Object result = evaluator.eval(new java.util.HashMap<>());
    assertThat(result).isInstanceOf(int[].class);
    assertThat((int[]) result).containsExactly(4, 5);
}

@Test
void testIntArraySumCompileAndExecute() {
    Evaluator<Map<String, Object>, Void, Object> evaluator =
            new MVEL().compileMapBlock(
                    "int[] a = [1, 2, 3, 4, 5]; return a.sum();",
                    Object.class, java.util.Set.of(), Map.of());
    Object result = evaluator.eval(new java.util.HashMap<>());
    assertThat(result).isEqualTo(15);
}

@Test
void testIntArrayFilterMapChainCompileAndExecute() {
    Evaluator<Map<String, Object>, Void, Object> evaluator =
            new MVEL().compileMapBlock(
                    "int[] a = [1, 2, 3, 4, 5]; return a.filter(x -> x > 2).map(x -> x * 10);",
                    Object.class, java.util.Set.of(), Map.of());
    Object result = evaluator.eval(new java.util.HashMap<>());
    assertThat(result).isInstanceOf(int[].class);
    assertThat((int[]) result).containsExactly(30, 40, 50);
}

@Test
void testPrimitiveStaticDispatchCompileAndExecute() {
    Evaluator<Map<String, Object>, Void, Object> evaluator =
            new MVEL().compileMapBlock(
                    "int x = 42; return x.toString();",
                    Object.class, java.util.Set.of(), Map.of());
    Object result = evaluator.eval(new java.util.HashMap<>());
    assertThat(result).isEqualTo("42");
}
```

- [ ] **Step 2: Run E2E tests**

Run: `mvn test -pl mvel3-core -Dtest=MVELTranspilerTest#testIntArrayFilterCompileAndExecute+testIntArraySumCompileAndExecute+testIntArrayFilterMapChainCompileAndExecute+testPrimitiveStaticDispatchCompileAndExecute`
Expected: PASS

- [ ] **Step 3: Run full project test suite**

Run: `mvn clean test`
Expected: ALL PASS

- [ ] **Step 4: Commit**

```bash
git add mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java
git commit -m "feat(#623): E2E compile-and-execute tests for collection methods and static dispatch

Refs #623"
```

## References

- `docs/specs/issue-623-collection-methods-primitives/2026-12-11-collection-methods-primitives-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:710-756` — MethodCallExpr handler
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:2499-2510` — second autoWrapPrimitiveWithMethod
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:2326` — Arrays.copyOfRange precedent
- `mvel3-core/src/test/java/org/mvel3/TranspilerTest.java` — test interface
- `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java:2007-2092` — #622 array tests
- GitHub #623 — Collection methods on primitives without autoboxing
- GitHub #622 — Array type unified literal (predecessor)
