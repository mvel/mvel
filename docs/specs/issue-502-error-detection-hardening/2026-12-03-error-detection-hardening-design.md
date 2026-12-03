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

## 1. Exception Hierarchy

Establish `MVELException` as the common base for all MVEL compilation failures:

```
MVELException (extends RuntimeException)
├── MVELParseException         — ANTLR/JavaParser parse failures
├── MVELTranspilerException    — transpiler/rewriter validation failures
└── MVELCompilationException   — javac compilation failures
```

Every exception in the hierarchy carries:
- `expression` — the original MVEL expression string
- `position` — line/column in the original expression (from ANTLR token position)
- `message` — human-readable description

**Existing types affected:**
- `MVELTranspilerException` — already exists but unused. Update to extend `MVELException`, add expression/position fields.
- `KieMemoryCompilerException` — replaced by `MVELCompilationException`. Existing catch sites updated.
- `InterpreterException` — stays separate (runtime error, not compilation). Already has line/column/expression fields.
- `ClassFilterException` — stays separate (security boundary).

## 2. Early Detection in Mvel3ToJavaParserVisitor

The ANTLR visitor (`Mvel3ToJavaParserVisitor`) is the shared entry point for both paths. Add validation checks during ANTLR→JavaParser AST conversion for constructs that are genuinely invalid MVEL.

**What counts as "genuinely invalid":**
- Syntactically valid Java that isn't valid MVEL — constructs the ANTLR grammar accepts (because it imports `JavaParser.g4`) but MVEL doesn't define semantics for
- Type errors detectable at parse time — operators applied to incompatible types when statically known
- MVEL-specific syntax with malformed structure — e.g., `modify` without a target, `!.` on a literal

**What does NOT count:**
- Constructs the compiled path can't handle yet (statement blocks, block-body lambdas, etc.) — those are feature gaps, not invalid MVEL

**Parity requirement:** `Mvel3InterpreterVisitor` must produce the same `MVELParseException` for the same invalid input. Both visitors walk the ANTLR parse tree; both should validate the same constraints.

**Implementation approach:** Validation is opt-in per visit method. Only add checks where there's a clear "this is wrong" judgment. The ANTLR parse tree context provides original expression positions for error messages.

## 3. Javac Error Mapping

When early detection doesn't catch something and javac fails, map the error back to the original MVEL expression.

**Source position tracking:** `MVELTranspiler.transpileContent()` has access to the ANTLR parse tree (original positions) and the generated JavaParser AST. When building the final `CompilationUnit`, record which generated Java lines correspond to the MVEL expression body. The mapping is best-effort — point the user at the right region, not exact character positions.

**Error wrapping:** `MVELCompiler.compileNoLoad()` catches `KieMemoryCompilerException` from javac and wraps it in `MVELCompilationException` with:
- The original MVEL expression
- Best-effort position mapping from generated Java line/column to MVEL expression region
- The javac error message retained as detail (not primary)
- Human-readable summary: "Compilation failed for expression: `<expr>`"

## 4. Bug Fix: Post-increment/decrement

The compiled path returns the new value instead of the old for `x++` and `x--`. The interpreted path is correct.

**Root cause:** In `MVELToJavaRewriter`, the handling of `UnaryExpr` with `POSTFIX_INCREMENT`/`POSTFIX_DECREMENT` likely rewrites `x++` into `x = x + 1` returning `x` (new value) instead of preserving Java's native postfix semantics.

**TDD approach:** Remove the `assumeTrue` from the two existing tests (`postIncrementReturnsOldValue`, `postDecrementReturnsOldValue`), let them fail on COMPILED, then fix the rewriter to preserve postfix semantics.

## 5. Lambda Persistence Corruption Fix

`LambdaCatalog.applySnapshot()` calls `LambdaUtils.createLambdaKeyFromMethodDeclarationString()` per entry with no error handling. Corrupt method declaration strings from prior failed compilations throw `ParseProblemException`, failing initialization and poisoning all subsequent runs.

**Recovery (read path):** Wrap per-entry processing in `applySnapshot()` with try-catch. On parse failure:
1. Log a warning identifying the corrupt entry
2. Delete the registry file (`lambda-registry.dat`)
3. Clear catalog state and return — runtime starts fresh with empty registry

**Prevention (write path):** `LambdaRuntime.persistSnapshot()` should not persist when the current run had compilation errors. Add a "had errors" flag checked before writing. Defense-in-depth — prevent corruption in addition to recovering from it.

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
