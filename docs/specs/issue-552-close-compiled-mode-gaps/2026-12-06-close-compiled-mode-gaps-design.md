# Design: Close COMPILED Mode Gaps (Epic #552)

## Overview

MVEL3's transpiler (COMPILED mode) skips ~150 tests that pass in INTERPRETED mode.
This epic closes all gaps through 8 child issues ordered by dependency and impact.

**Measured state:** 191 total skips — ~109 `assumeTrue` (compiled-mode conditional),
~45 fixable `@Disabled`, ~38 deliberate won't-port `@Disabled`.

**Goal:** 0 skips excluding won't-port. Each child issue reduces the skip count
by its category's test count.

## Architecture Context

The transpiler has two modes, decided by `containsBlockSemicolon(expr)` in
`MVEL.compileExpression()`:

- **EXPRESSION**: parses as single expression, wraps in `ReturnStmt`. Works.
- **BLOCK**: wraps in `{...}`, parses as `BlockStmt`. Parsing works but
  downstream processing is incomplete — no return injection, no variable
  write-back, limited scoping.

The `MVELToJavaRewriter` walks the JavaParser AST to resolve names
(`x` → `map.get("x")`), handle type coercion, and rewrite operators.
It currently has no handling for `LambdaExpr`, `MethodReferenceExpr`,
or multi-statement variable scoping.

## Child Issues (Dependency Order)

### 1. Statement Block Transpilation (~45 tests)

**Root cause:** `MVELTranspiler.transpileContent()` parses block input correctly
but: (a) doesn't inject `return` for the last expression — commented-out code
at lines 215-229 of MVELTranspiler, (b) doesn't scope variables across
statements, (c) doesn't write modified variables back to map context.

**Fix approach:**
- Uncomment and complete the return-injection logic for block mode
- Add variable declaration tracking to `MVELToJavaRewriter` so that
  variables declared in earlier statements are visible to later ones
- Generate `map.put(key, value)` calls for modified variables in MAP context
  (similar to `repopulateMapBlock` in the template system)

**Return injection semantics (D4):** Use MVEL2's implicit-return behavior:
the last `ExpressionStmt` in a block is converted to a `ReturnStmt`.
Limited to the simple case initially — if a block ends with `if/for/while`,
the last expression within each terminal branch gets return injection.
This matches MVEL2 behavior and is what the commented-out code was designed
to do.

**Variable write-back scope (D5):** Only pre-existing context variables
(those already in the caller's map) are written back via `map.put()`.
Block-local variables declared with `var` are not written back — they
are synthetic locals that shouldn't pollute the caller's context.
The `VariableAnalyser` already distinguishes declared vs referenced
variables; use that classification.

**Affected tests:** ControlFlowTest (~30), AssignmentTest (~5),
CollectionTest (~2), TypeCoercionTest (~2), MethodInvocationTest (~1),
MutationBlockTest (~2), LambdaTest (~1).

**Verification:** Remove `assumeTrue` guards, run
`mvn test -Dtest="org.mvel3.tck.**"` — these tests pass in both modes.

### 2. FQCN Resolution (~16 tests)

**Root cause:** Fully-qualified class names (`java.lang.Math`,
`java.lang.Character`, `java.util.regex.Pattern`, `java.util.Arrays`,
`java.math.MathContext.DECIMAL128`) bypass the import mechanism. The
type solver can't resolve them.

This includes 4 tests previously attributed to BigDecimal operator
rewriting that actually fail with "Unsolved symbol DECIMAL128" — the
rewriter injects `java.math.MathContext.DECIMAL128` as a FQCN expression
(`MVELToJavaRewriter.java:152`, `OverloadRewriter.java:43`) and the
type solver fails to resolve the chain. Same root cause as other FQCN
failures.

**Fix approach:** Teach the type resolver or rewriter to handle FQCN
references — either by auto-importing the package and rewriting to the
simple name, or by adding FQCN support to the symbol solver configuration.

**Affected tests:** ~10 `@Disabled` (ImportTest, ArithmeticTest,
TypeCoercionTest, StringTest, CollectionTest, ControlFlowTest) +
4 `@Disabled` DECIMAL128 tests (TypeCoercionTest) +
2 `assumeTrue` (PropertyAccessTest, MethodInvocationTest).

**Verification:** Remove `@Disabled`/`assumeTrue`, confirm tests pass.

### 3. Hidden-Class Visibility (~3 tests)

**Root cause:** 3 `@Disabled` tests fail with `NoClassDefFoundError` for
`OperatorDescriptor` and `SourcePositionMap` at runtime. These classes
are defined in `mvel3-core` itself (`o.m.operator.OperatorDescriptor`,
`o.m.transpiler.SourcePositionMap`) — not missing dependencies.

The generated evaluator class is loaded via
`MethodHandles.Lookup.defineHiddenClass()`, and the hidden class can't
see MVEL3 internal classes. This is a classloader visibility issue.

**Fix approach:** Investigate whether generated code references these
internal classes directly. Generated evaluator code should be
self-contained with only JDK and user-class dependencies. If the
references leak into generated source, remove them from the generated
output. If it's a classloader visibility issue, fix in
`ClassManager.define()`.

**Affected tests:** 3 `@Disabled` (PropertyAccessTest lines 968, 975;
TypeCoercionTest line 437).

### 4. Internal JDK Type Inference (~11 tests)

**Root cause:** When the transpiler resolves `List.of(1,2,3)`, the type
solver returns `java.util.ImmutableCollections$ListN` instead of
`java.util.List`. The internal JDK class is not accessible via standard
imports, breaking javac compilation.

This is distinct from the FQCN issue (child 2) — FQCN is about resolving
user-written qualified names. This is about the type solver returning
internal types for standard API calls.

**Fix approach:** Add a type-mapping layer that maps internal JDK types
to their public supertypes. `ImmutableCollections$ListN` →
`java.util.List`, `ImmutableCollections$MapN` → `java.util.Map`, etc.
This can be a lookup table in the type resolver.

**Affected tests:** CollectionTest (5 tests), LambdaTest (4 tests),
ControlFlowTest (2 tests) — all skip with "type inference exposes
internal JDK types."

### 5. Lambda Type Inference (~27 tests)

**Root cause:** ALL lambdas skip in COMPILED mode (not just block-body).
`DualModeTest.assertEvalLambda()` unconditionally skips COMPILED.
When variables come from `Map<String, Object>`, `map.get("list")`
returns `Object`. The type solver can't infer that it's `List<Integer>`,
so lambda parameter types are unresolvable. The rewriter has zero
lambda-specific logic.

**Fix approach — type propagation (D6):** Enhance the rewriter to
propagate declared variable types through `TranspilerContext` and
generate typed casts at map extraction points based on those declarations.
When the user declares `list` as `List<Integer>` in the builder API, the
transpiler knows the type and can generate
`((List<Integer>) map.get("list"))`. For undeclared types, fail at
compile time with a clear error rather than silently producing wrong
bytecode.

This preserves the core value proposition of transpile-to-Java: compile-
time type safety. Cast injection based on declared types is a hybrid
approach — it uses type propagation from declarations and generates
explicit casts only where the map context erases the type.

**Depends on:** Child 4 (internal JDK types) — some lambda tests also
fail due to internal type resolution.

**Affected tests:** ~7 expression lambdas + ~20 block-body lambdas
in LambdaTest.

**Verification:** Remove the `assumeTrue` in `DualModeTest.assertEvalLambda()`,
confirm lambda tests pass in COMPILED mode.

### 6. Method Reference Handling (~7 tests)

**Root cause:** The javaparser symbol solver throws
`UnsupportedOperationException` when resolving unbound method references
(e.g. `String::toUpperCase`). This propagated through `calculateResolvedType()`
calls in `maybeCoerceArguments` (argument type resolution), scope resolution
in `MethodCallExpr` handling, and variable initializer resolution.

**Fix approach:** Skip `calculateResolvedType()` for `MethodReferenceExpr`
arguments in `maybeCoerceArguments` (they don't need coercion — javac handles
type inference). Catch `UnsupportedOperationException` at targeted
`calculateResolvedType()` sites — not the outer `rewriteNode` catch, which
would swallow the deliberate `UnsupportedOperationException` from the
BigDecimal bitwise complement case.

**Depends on:** Lambda type inference (child 5) — same type resolution
machinery needed.

**Affected tests:** 2 tests enabled by #559, 3 more by #564 (same root cause).
5 remaining skips are for other issues (#563, #565, #566).

### 7. Null-Safe `!.` Operator (4 tests)

**Root cause:** Rewriter code exists (`NullSafeFieldAccessExpr` and
`NullSafeMethodCallExpr` handling at lines 372-434 of MVELToJavaRewriter).
Tests still skip — likely edge cases in interaction with the symbol
solver or specific expression shapes.

**Fix approach:** Debug the 4 failing tests to find the specific edge
case. The rewriter infrastructure is in place; this is likely a small fix.

**Affected tests:** 4 `assumeTrue` in PropertyAccessTest.

### 8. Miscellaneous Gaps (~8 tests)

Remaining tests that don't cluster into the above categories:

| Sub-category | Tests | Approach |
|--------------|-------|----------|
| Cast conversions | 2 | Debug edge cases in cast transpilation |
| In-expression assignment (`x = y = 5`) | 2 | Add chained assignment support to rewriter |
| `instanceof` type checking | 1 | Debug instanceof transpilation |
| String indexing via `[]` | 1 | Rewrite `str[i]` to `str.charAt(i)` |
| Error message differences | 1 | Align error messages |
| Void method expressions | 2 | MVEL3 can't use void as expression value — may be won't-port |
| Null comparisons | 4 | NPE on null relational/BigDecimal — may need null-safe wrappers |
| Generic type erasure | 1 | `foo.get()` returns Object — same root cause as lambda inference |
| Static method override | 1 | `BRef.getSize` resolves to `ARef.getSize` — symbol solver bug |
| String literal member ref | 1 | `"test".matches(...)` — type solver issue |
| Compact-with/modify/with | 3 | Verify: block-mode parsing failure vs rewriter gap |

Some of these may turn out to be won't-port once investigated.

## Verification Criterion

`mvn test -pl mvel3-core -Dtest="org.mvel3.tck.**"` — 0 skips
(excluding won't-port `@Disabled` tests in `Mvel2UnportedTest`
and other deliberate exclusions).

## References

- mvel/mvel#552 — this epic
- mvel/mvel#548 — parent epic (interpreted gaps, closed)
- mvel/mvel#535 — grandparent epic (session 1)
- `MVELTranspiler.java` lines 109-120 — EXPRESSION vs BLOCK branching
- `MVELTranspiler.java` lines 215-229 — commented-out return injection
- `MVELToJavaRewriter.java` lines 372-434 — null-safe operator handling
- `MVELToJavaRewriter.java:152`, `OverloadRewriter.java:43` — DECIMAL128 FQCN injection
- `OperatorDescriptor.java` — in mvel3-core, not external dependency
- `SourcePositionMap.java` — in mvel3-core, not external dependency
- `DualModeTest.java` line 47 — lambda COMPILED skip
- `CompilationUnitGenerator.java` — evaluator template system
- Design review: `/Users/mdproctor/reviews/mvel/issue-552-decision-20261206-234611/`
