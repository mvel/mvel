# Lambda Type Inference in Compiled Mode

**Issue:** mvel/mvel#558
**Parent:** mvel/mvel#552
**Dependency:** mvel/mvel#557 (closed — internal JDK type mapping)

## Problem

All 30 lambda/method-reference tests in `LambdaTest` skip COMPILED mode.
The root cause is a chain of three missing capabilities:

1. **Generic type erasure at the API boundary.** `MVEL.getTypeMap()` infers
   types from runtime values using `ClassUtils.publicType(value.getClass())`.
   This produces raw types: `List.of("hello")` becomes `Type(List.class, "")`
   — the `<String>` generic parameter is lost.

2. **No lambda awareness in the rewriter.** `MVELToJavaRewriter` has no
   `LambdaExpr` case. Lambda parameters are not added to `declaredVars`,
   so the NameExpr rewriting path may try to rewrite them as map/pojo
   accesses. The `default` branch just recurses into children.

3. **No lambda parameter type resolution.** JavaParser's symbol solver can
   resolve lambda parameter types from functional interface context (e.g.,
   `Stream<String>.map(Function<? super String, R>)` → `x` is `String`),
   but only when the receiver has correct generic parameters. Without
   generics on the variable declaration, the solver sees `Stream<Object>`
   and can't infer anything useful.

## Affected Tests

30 test methods in `LambdaTest`, all parameterized across INTERPRETED/COMPILED:

| Category | Count | Skip reason |
|----------|-------|-------------|
| Expression lambdas | 7 | `assertEvalLambda` — "cannot resolve lambda param types" |
| Block-body lambdas | 15 | "block-body lambdas" |
| Method references | 7 | "method references" |
| Typed params / capture | 3 | "lambda + List type inference" |

Note: some tests have multiple skip reasons (e.g., block-body + method ref
in a chain). The counts above reflect the primary skip reason per test.

## Design

### Layer 1: Runtime Generic Inference

**Where:** `MVEL.getTypeMap(Map<String, ?> vars)` (MVEL.java:275)

**What:** When a value is a `Collection`, inspect its first element to
determine the element type. When a value is a `Map`, inspect the first
entry for key and value types.

**Rules:**

| Runtime value | Inferred Type |
|---------------|---------------|
| `List.of("a", "b")` | `Type(List.class, "<String>")` |
| `List.of(1, 2, 3)` | `Type(List.class, "<Integer>")` |
| `Map.of("k", 1)` | `Type(Map.class, "<String, Integer>")` |
| `List.of()` (empty) | `Type(List.class, "")` — raw, no inference |
| `new ArrayList<>()` (empty) | `Type(List.class, "")` — raw |
| `"hello"` (non-collection) | `Type(String.class, "")` — unchanged |
| `null` | `Type(null, "")` — unchanged |

**Element type mapping:** Use `ClassUtils.publicType()` on the sampled
element to avoid internal JDK types (leverages #557's fix).

**Nested generics:** First iteration samples one level deep only.
`List<List<String>>` infers `<List>` not `<List<String>>`. Deeper
inference can be added later if needed.

**Location:** New private method `inferGenerics(Object value, Class<?> rawType)`
in `MVEL.java`, called from `getTypeMap()`.

### Layer 2: Rewriter Lambda Awareness

**Where:** `MVELToJavaRewriter.rewriteNode(Node)` (MVELToJavaRewriter.java:179)

**What:** Add a `"LambdaExpr"` case to the switch. When entering a lambda:

1. Extract parameter names from the `LambdaExpr`
2. Record which names are new (not already in `declaredVars`)
3. Add new names to `declaredVars`
4. Recurse into the lambda body via `rewriteChildren()`
5. Remove only the names that were new (from step 2)

Step 5 ensures lambda parameter names don't leak into the outer scope
while preserving any outer declarations that a lambda param might shadow.
This handles nested lambdas correctly.

**Method references:** `MethodReferenceExpr` has no parameters to track.
The rewriter's `default` branch already recurses into children, which
is correct — no additional case needed.

### Layer 3: Symbol Resolution

**No code changes required.** JavaParser's symbol solver already handles
lambda parameter type inference from functional interface context. With
correct generics on variable declarations (Layer 1) and lambda params
excluded from rewriting (Layer 2), the solver resolves types naturally.

**What happens at resolution time:**
1. `list` is declared as `List<String>` (from Layer 1)
2. `list.stream()` resolves to `Stream<String>` (JavaParser solver)
3. `.map(x -> ...)` sees `Function<? super String, ? extends R>` (solver)
4. `x` is inferred as `String` (solver)
5. `x.toUpperCase()` resolves normally (solver)

### Layer 4: Test Changes

**Where:** `LambdaTest.java` and `DualModeTest.java`

**What:**
1. Remove all `assumeTrue(mode != ExecutionMode.COMPILED, ...)` guards
   from LambdaTest
2. Remove the `assertEvalLambda` method from `DualModeTest` (or keep it
   as an alias for `assertEval` without the assumption)
3. For tests where runtime inference produces correct generics (most cases),
   no other changes needed
4. For edge cases where inference fails (empty collections, complex nested
   generics), add explicit type declarations via the builder API or add
   typed variables to the test vars map

## Error Handling

**Empty collections:** When `getTypeMap()` can't infer generics (empty
collection), the lambda expression compiles with raw types. JavaParser's
solver may still resolve some cases (e.g., typed lambda params like
`(String x) -> ...`). When it can't, javac produces a type error. The
existing `MVELCompilationException` wrapping in `MVELCompiler.compile()`
surfaces this as a clear error message.

**Heterogeneous collections:** When a collection has mixed element types
(e.g., `List.of("hello", 42)`), the first element determines the inferred
type. This may cause compilation failures downstream. This is acceptable —
MVEL expressions operating on heterogeneous collections with lambdas are
an edge case that should use explicit declarations.

## Scope Boundaries

**In scope:**
- Runtime generic inference for Collection and Map values
- Lambda parameter scope tracking in the rewriter
- Removing COMPILED-mode skips from all 30 LambdaTest tests
- Method reference support (falls out from generic inference)

**Out of scope:**
- Nested generic inference (e.g., `List<List<String>>`)
- Generic inference for non-collection types (e.g., `Optional<String>`)
- Builder API changes (the API already supports generics)
- Changes to the ANTLR grammar or visitor (lambda parsing is correct)

## References

- MVEL.java:275 — `getTypeMap()`, the runtime type inference entry point
- MVELToJavaRewriter.java:179 — `rewriteNode()`, where lambda case is added
- MVELToJavaRewriter.java:518 — NameExpr case that checks `declaredVars`
- LambdaExpressionConverter.java:93 — creates `UnknownType` for lambda params
- TranspilerContext.java:112 — `findDeclarations()` for type lookup
- MVELCompiler.java:134 — Map context `EvalPre` that generates casts
- Type.java — `generics` field that carries generic type parameters
- Declaration.java:48 — constructor accepting generics string
