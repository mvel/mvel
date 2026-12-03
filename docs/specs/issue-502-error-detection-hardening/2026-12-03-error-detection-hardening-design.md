# Error Detection Hardening — Design Spec

**Issue:** mvel/mvel#502
**Branch:** `issue-502-error-detection-hardening`
**Date:** 2026-12-03

## Goal

Harden error detection quality across compiled and interpreted paths so that:
1. Invalid MVEL is caught early in the shared parser layer, with both paths producing the same errors
2. When javac compilation fails, errors map back to the original MVEL expression
3. The exception hierarchy is unified and descriptive
4. Known bugs (post-increment/decrement) are fixed
5. Lambda persistence corruption is handled gracefully
6. Cross-path consistency is verified thoroughly — when inconsistencies are found and the fix is straightforward and user-valuable, fix them

## Non-Goals

- Making the compiled path support all 100 skipped test categories (statement blocks, block-body lambdas, etc.). Those are compiled-path feature gaps for separate issues.
- Auto-fallback from compiled to interpreted. If interpreted handles something compiled doesn't, that's a compiled-path bug, not an unsupported construct.

## Scope Acknowledgment

Issue #502 enumerates 100 compiled-path test failures with suggested error messages ("Statement blocks not supported in compiled mode," etc.). This spec narrows the error detection work to **genuinely invalid MVEL** — input that neither path should accept — rather than generating clear error messages for compiled-path feature gaps. The 98 compiled-path feature gaps (excluding the 2 post-increment/decrement bugs fixed here) remain as the existing skipped tests in `Mvel3InterpreterTest`. They will be addressed by separate issues that implement the missing compiled-path support. This is a deliberate scope decision: parity of error detection is more valuable at alpha than polished error messages for known feature gaps.

## 1. Exception Hierarchy

Establish `MVELException` as the common base for all MVEL failures (compile-time and runtime):

```
MVELException (extends RuntimeException)
├── MVELParseException         — ANTLR/JavaParser parse failures
├── MVELTranspilerException    — transpiler/rewriter validation failures
├── MVELCompilationException   — javac compilation failures
├── ClassFilterException       — class filter violations (security boundary)
└── InterpreterException       — runtime interpretation errors
```

Every exception in the hierarchy carries:
- `expression` — the original MVEL expression string
- `position` — line/column in the original expression (from ANTLR token position)
- `message` — human-readable description

`InterpreterException` already has `expression`, `line`, `column`, and `subExpression` fields — these align with the base class fields. `subExpression` becomes a specialization. `ClassFilterException` already has `line`, `column`, and `className` via its `Violation` record — it is a compilation failure and belongs in the hierarchy. Callers can still catch it specifically.

**Existing types affected:**
- `MVELTranspilerException` — already exists but unused. Update to extend `MVELException`, add expression/position fields.
- `KieMemoryCompilerException` — replaced by `MVELCompilationException` **only at the javac compilation error throw site** (`KieMemoryCompiler.compileNoLoad()` line 122). The other two throw sites (`persistByteCode()` line 87 for file I/O, `JavaCompiler.getJavaCompiler()` lines 166/168 for javac tool discovery) are infrastructure failures with no MVEL expression context — these retain `KieMemoryCompilerException` as a plain `RuntimeException` outside the `MVELException` hierarchy.
- `InterpreterException` — updated to extend `MVELException`. Already has the right fields.
- `ClassFilterException` — updated to extend `MVELException`.

**ANTLR parser integration:** `Antlr4MvelParser.parse()` and `parseExpressionAsAntlrAST()` currently throw raw `RuntimeException` for syntax errors. These must throw `MVELParseException` instead — this is where most parse errors actually originate and is the most critical integration point for the new hierarchy.

## 2. Early Detection via Shared Validation

The compiled and interpreted paths use **separate** ANTLR visitors on the same parse tree:
- **Compiled:** `Mvel3ToJavaParserVisitor` — converts ANTLR tree to JavaParser AST
- **Interpreted:** `Mvel3InterpreterVisitor` — interprets ANTLR tree directly

Both extend the ANTLR-generated `Mvel3ParserBaseVisitor`, sharing the grammar but not the visitor logic.

**Shared validation utility:** To avoid duplicating validation checks across both visitors, extract validation logic into a shared `MvelValidation` utility class with static methods callable from either visitor. Each visitor calls `MvelValidation.validateX(ctx)` at the appropriate visit method. This is a single source of truth — validation logic lives in one place, both visitors call it, and parity is guaranteed by construction.

**What counts as "genuinely invalid":**
- Syntactically valid Java that isn't valid MVEL — constructs the ANTLR grammar accepts (because it imports `JavaParser.g4`) but MVEL doesn't define semantics for
- Type errors detectable at parse time — operators applied to incompatible types when statically known
- MVEL-specific syntax with malformed structure — e.g., `modify` without a target, `!.` on a literal

**What does NOT count:**
- Constructs the compiled path can't handle yet (statement blocks, block-body lambdas, etc.) — those are feature gaps, not invalid MVEL

**Parity requirement:** Both visitors must produce the same `MVELParseException` for the same invalid input. The shared `MvelValidation` utility enforces this.

**Implementation approach:** Validation is opt-in per construct. Only add checks where there's a clear "this is wrong" judgment. The ANTLR parse tree context provides original expression positions for error messages.

## 3. Javac Error Mapping

When early detection doesn't catch something and javac fails, map the error back to the original MVEL expression.

**Source position tracking:** During ANTLR→JavaParser conversion, `Mvel3ToJavaParserVisitor` maintains a `tokenIdJPNodeMap` that maps ANTLR tokens to JavaParser nodes. This mapping needs to be extended to track line-number correspondence: when the final `CompilationUnit` is serialized to Java source for javac, record the offset between the MVEL expression body and the generated Java source lines. This is a simple calculation — the generated evaluator class has a fixed preamble (package, imports, class declaration, variable bindings) followed by the MVEL expression body. The preamble line count is the offset.

**Mapping data structure:** A `SourcePositionMap` record carrying:
- `expressionStartLine` — the generated Java line where the MVEL expression body begins
- `originalExpression` — the MVEL expression string

This is built during `MVELTranspiler.transpileContent()` and passed alongside the `CompilationUnit` through to the compilation stage.

**Error wrapping:** The javac compilation happens in `MVELCompiler.compileEvaluator()` → `compileEvaluatorClass()` → `KieMemoryCompiler.compile()`. The wrapping point is `MVELCompiler.compileEvaluator()` (or `MVELCompiler.compile()`), which catches `KieMemoryCompilerException` from the javac path and wraps it in `MVELCompilationException` with:
- The original MVEL expression
- Position mapping: subtract `expressionStartLine` from the javac error line to get the approximate MVEL expression line
- The javac error message retained as detail (not primary)
- Human-readable summary: "Compilation failed for expression: `<expr>`"

Note: `MVELCompiler.compileNoLoad()` handles transpilation, not javac compilation. The name collision with `KieMemoryCompiler.compileNoLoad()` is confusing but they are in different classes with different responsibilities.

## 4. Bug Fix: Post-increment/decrement

The compiled path returns the new value instead of the old for `x++` and `x--`. The interpreted path is correct.

**Root cause:** `MVELToJavaRewriter.ensurePrefixForm()` (line 1124-1130) intentionally converts postfix to prefix: `x++` → `++x`. The comment at line 1092-1094 explains the motivation: "Postfix returns the OLD value, so context.put("x", x++) would write the pre-increment value. Convert to the equivalent prefix form so the NEW value is what gets written back to the context."

This solves the write-back problem (the context map needs the new value) but breaks the return-value semantics (the expression result should be the old value).

**Resolution strategy:** The fix requires separating the write-back and return concerns:
1. Capture the old value in a temp variable before the increment
2. Perform the increment and write-back (new value to context)
3. Return the old value

Generated code pattern: `int _old_x = x; x++; context.put("x", x); return (R) _old_x;`

**TDD approach:** Remove the `assumeTrue` from the two existing tests (`postIncrementReturnsOldValue`, `postDecrementReturnsOldValue`), let them fail on COMPILED, then fix the rewriter.

## 5. Lambda Persistence Corruption Fix

`LambdaCatalog.applySnapshot()` calls `LambdaUtils.createLambdaKeyFromMethodDeclarationString()` per entry with no error handling. Corrupt method declaration strings throw `ParseProblemException`, failing initialization and poisoning all subsequent runs.

**Architectural constraint:** `LambdaCatalog` is documented as pure — no filesystem access, no parsing of persisted files, no system-property reads. Recovery logic must not violate this.

**Recovery (read path):** The recovery belongs in `LambdaRuntime.initialize()` (line 94-104), which already has access to the registry file via `config.registryFile()`, has a try-catch around the load path (currently catches `IOException` only), and has `resetAndRemoveAllPersistedFiles()` built for exactly this recovery. The fix: in `LambdaRuntime.initialize()`, extend the existing catch to also handle `RuntimeException` (specifically `ParseProblemException` from `catalog.applySnapshot()`), log a warning, call `resetAndRemoveAllPersistedFiles()`, and return with an empty registry. `LambdaCatalog` stays pure.

This integrates with the existing `InvalidLambdaRegistryException` mechanism — format validation errors from `LambdaRegistryStore` and parse failures from `LambdaCatalog.applySnapshot()` are both caught at the same point in `LambdaRuntime.initialize()`.

**Prevention (write path):** Before implementing a "had errors" flag, trace the actual control flow to verify whether corruption can originate from the write path. If a failing compilation throws `KieMemoryCompilerException` before reaching `persistSnapshot()`, the corrupt state never gets written — the flag would solve a problem that doesn't exist. Investigation during implementation will determine whether write-path prevention is needed.

**Related:** The `LambdaUtils` TODO "support generic types and arrays" may be related to some parse failures, since method signatures with generics may be the source of some corrupt entries. Acknowledged but not in scope for this issue.

## 6. Cross-Path Consistency Testing

New test class `CrossPathConsistencyTest` that systematically tests both paths with identical inputs and asserts identical outcomes (same result or same error type).

**Test categories:**

| Category | Examples |
|----------|----------|
| Division by zero | `10 / 0`, `10.0 / 0`, `10 / 0.0`, `BigDecimal / zero` |
| Overflow | `Integer.MAX_VALUE + 1`, `Long.MAX_VALUE + 1`, mixed int/long |
| Type coercion edge cases | `BigDecimal + int`, `null + 1`, `"3" + 4`, `true + 1` |
| Null handling | `null == null`, `null + "str"`, `null.method()`, `null !. method()` |
| Unicode | Unicode identifiers, Unicode in string literals, emoji in strings |
| Invalid syntax | Unclosed parens, dangling operators, empty expressions, `;;` |
| Recursive/deep nesting | Deeply nested ternaries, long method chains, nested lambdas |

**Decision framework for inconsistencies:**
- Both paths agree → parity confirmed, test passes
- One accepts, other rejects → should it be valid MVEL? Fix the wrong path. Straightforward fixes done in this issue; large fixes filed as separate issues.
- Both produce different results for same valid input → bug, fix it

## Testing Strategy

All work is TDD:
1. Write tests asserting desired behavior (clear exceptions, correct values, parity)
2. Confirm they fail
3. Implement the fix
4. Confirm they pass

Test organization:
- **Exception hierarchy tests** — verify exception types, messages, and position fields
- **Early detection tests** — invalid MVEL produces `MVELParseException` on both paths
- **Javac mapping tests** — when javac fails, the exception references MVEL expression, not generated code
- **Post-increment/decrement** — existing tests in `Mvel3InterpreterTest`, remove `assumeTrue`
- **Lambda corruption** — test with intentionally corrupt registry file, verify graceful recovery
- **`CrossPathConsistencyTest`** — new class, thorough exploration across all categories

## Pre-existing TODOs in Touched Files

Files this spec modifies contain 14 TODO comments (parser converters, `MVELToJavaRewriter`, `LambdaKey`, `LambdaUtils`). None are in scope for this issue. The ones most relevant to this work:
- `LambdaUtils`: "TODO: support generic types and arrays" — may contribute to lambda parse failures
- `MVELToJavaRewriter`: two `@TODO` items for method call scoping and primitive type support — may surface during cross-path testing

These are acknowledged as pre-existing debt. If cross-path consistency testing surfaces issues directly caused by them, file separate issues.

## References

- mvel/mvel#502 — issue description and failure categories
- mvel/mvel#499 — parameterized tests that revealed the 100 compiled-path skips
- `src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — shared ANTLR visitor
- `src/main/java/org/mvel3/transpiler/MVELTranspiler.java` — transpilation pipeline
- `src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — AST rewriter (post-increment bug)
- `src/main/java/org/mvel3/transpiler/MVELTranspilerException.java` — existing unused exception
- `src/main/java/org/mvel3/javacompiler/KieMemoryCompiler.java` — javac compilation
- `src/main/java/org/mvel3/javacompiler/KieMemoryCompilerException.java` — to be replaced
- `src/main/java/org/mvel3/MVELCompiler.java` — orchestrates transpile → compile → load
- `src/main/java/org/mvel3/lambdaextractor/LambdaCatalog.java` — `applySnapshot()` corruption point
- `src/main/java/org/mvel3/lambdaextractor/LambdaRuntime.java` — persistence lifecycle
- `src/main/java/org/mvel3/lambdaextractor/LambdaRegistryStore.java` — file I/O and validation
- `src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — interpreter visitor (parity target)
- `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — existing parameterized tests
- `HANDOFF.md` — lambda corruption documentation, compiled-path failure categories
- `docs/specs/issue-502-error-detection-hardening/decisions.md` — D1-D7
- Light spec review (R1-01 through R1-12) — factual corrections applied to this spec
