# Design: Close COMPILED Mode Gaps (Epic #552)

## Overview

MVEL3's transpiler (COMPILED mode) skips ~150 tests that pass in INTERPRETED mode.
This epic closes all gaps through 7 child issues ordered by dependency and impact.

**Measured state:** 191 total skips — 104 `assumeTrue` (compiled-mode conditional),
~50 fixable `@Disabled`, ~38 deliberate won't-port `@Disabled`.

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

**Affected tests:** ControlFlowTest (~30), AssignmentTest (~5),
CollectionTest (~2), TypeCoercionTest (~2), MethodInvocationTest (~1),
MutationBlockTest (~2), LambdaTest (~1).

**Verification:** Remove `assumeTrue` guards, run
`mvn test -Dtest="org.mvel3.tck.**"` — these tests pass in both modes.

### 2. FQCN Resolution (~12 tests)

**Root cause:** Fully-qualified class names (`java.lang.Math`,
`java.lang.Character`, `java.util.regex.Pattern`, `java.util.Arrays`)
bypass the import mechanism. The type solver can't resolve them.

**Fix approach:** Teach the type resolver or rewriter to handle FQCN
references — either by auto-importing the package and rewriting to the
simple name, or by adding FQCN support to the symbol solver configuration.

**Affected tests:** ~10 `@Disabled` (ImportTest, ArithmeticTest,
TypeCoercionTest, StringTest, CollectionTest, ControlFlowTest) +
2 `assumeTrue` (PropertyAccessTest, MethodInvocationTest).

**Verification:** Remove `@Disabled`/`assumeTrue`, confirm tests pass.

### 3. BigDecimal Operator Rewriting (~6 tests)

**Root cause:** `NoClassDefFoundError` for `DECIMAL128`,
`OperatorDescriptor`, `SourcePositionMap`. These are likely classpath
issues — the classes exist in a dependency but aren't available at
test runtime.

**Fix approach:** Investigate the dependency chain. If the classes
are in `drools-compiler` or another dependency, add the correct
test-scope dependency. If they're internal, refactor the operator
rewriting to avoid the missing classes.

**Depends on:** D2 ordering — may depend on FQCN fix for `DECIMAL128`.

**Affected tests:** ~6 `@Disabled` (TypeCoercionTest, PropertyAccessTest).

**Verification:** Remove `@Disabled`, confirm no `NoClassDefFoundError`.

### 4. Lambda Type Inference (~22 tests)

**Root cause:** ALL lambdas skip in COMPILED mode (not just block-body).
`DualModeTest.assertEvalLambda()` unconditionally skips COMPILED.
When variables come from `Map<String, Object>`, `map.get("list")`
returns `Object`. The type solver can't infer that it's `List<Integer>`,
so lambda parameter types are unresolvable. The rewriter has zero
lambda-specific logic.

**Fix approach:** Two potential strategies:
- **Cast injection:** Generate explicit casts at map extraction points.
  `((List<Integer>) map.get("list")).stream().map(x -> x + 1)`. Requires
  type hints from the user or from declared variable types in
  `TranspilerContext`.
- **Type propagation:** Enhance the rewriter to propagate generic type
  arguments through stream chains. More robust but significantly harder.

This is the hardest problem in the epic. The approach decision will be
made when this child issue starts, after statement blocks and FQCN
provide more context on the rewriter's capabilities.

**Affected tests:** ALL 22 lambda tests in LambdaTest (expression +
block-body), plus the LambdaTest statement-block test.

**Verification:** Remove the `assumeTrue` in `DualModeTest.assertEvalLambda()`,
confirm lambda tests pass in COMPILED mode.

### 5. Method Reference Handling (~7 tests)

**Root cause:** `MethodReferenceExpr` not handled in
`MVELToJavaRewriter.rewriteNode()`. The scope expression isn't rewritten
(`ctx::methodName` where `ctx` needs map extraction fails).

**Fix approach:** Add `MethodReferenceExpr` case to `rewriteNode()`.
Rewrite the scope expression the same way method calls are rewritten.
Shares the type-inference infrastructure from lambda work.

**Depends on:** Lambda type inference (issue 4) — same type resolution
machinery needed.

**Affected tests:** 7 `assumeTrue` in LambdaTest.

### 6. Null-Safe `!.` Operator (4 tests)

**Root cause:** Rewriter code exists (`NullSafeFieldAccessExpr` and
`NullSafeMethodCallExpr` handling at lines 372-434 of MVELToJavaRewriter).
Tests still skip — likely edge cases in interaction with the symbol
solver or specific expression shapes.

**Fix approach:** Debug the 4 failing tests to find the specific edge
case. The rewriter infrastructure is in place; this is likely a small fix.

**Affected tests:** 4 `assumeTrue` in PropertyAccessTest.

### 7. Miscellaneous Gaps (~8 tests)

Remaining tests that don't cluster into the above categories:

| Sub-category | Tests | Approach |
|--------------|-------|----------|
| Cast conversions | 2 | Debug edge cases in cast transpilation |
| In-expression assignment (`x = y = 5`) | 2 | Add chained assignment support to rewriter |
| `instanceof` type checking | 1 | Debug instanceof transpilation |
| List literal type (`Arrays.ArrayList` vs `ArrayList`) | 1 | Type erasure or cast |
| String indexing via `[]` | 1 | Rewrite `str[i]` to `str.charAt(i)` |
| Error message differences | 1 | Align error messages |
| Void method expressions | 2 | MVEL3 can't use void as expression value — may be won't-port |
| Null comparisons | 4 | NPE on null relational/BigDecimal — may need null-safe wrappers |
| Generic type erasure | 1 | `foo.get()` returns Object — same root cause as lambda inference |
| Static method override | 1 | `BRef.getSize` resolves to `ARef.getSize` — symbol solver bug |
| String literal member ref | 1 | `"test".matches(...)` — type solver issue |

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
- `DualModeTest.java` line 47 — lambda COMPILED skip
- `CompilationUnitGenerator.java` — evaluator template system
