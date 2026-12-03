# HANDOFF — mvel

## Last Session

Working on #502 — error detection hardening. Branch: `issue-502-error-detection-hardening`.

**What was done:**

1. **Unified exception hierarchy** — `MVELException` base class with `MVELParseException`, `MVELTranspilerException`, `MVELCompilationException` as subtypes. `InterpreterException` and `ClassFilterException` re-parented under `MVELException`. All exceptions carry original MVEL expression and position.

2. **ANTLR parser integration** — `Antlr4MvelParser.parseExpressionAsAntlrAST()` and `parse()` now throw `MVELParseException` with line/column context instead of raw `RuntimeException`.

3. **Javac error wrapping** — `MVELCompiler.compile()` catches `KieMemoryCompilerException` and wraps in `MVELCompilationException` with the original MVEL expression. Generated class filenames (`GeneratorEvaluator__`) stripped from error messages via `SourcePositionMap.cleanJavacErrors()`.

4. **Interpreter error unification** — `IllegalArgumentException` in `toBoolean()` replaced with `InterpreterException`. MVEL `throw` of non-exception values preserved as `RuntimeException` for catch semantics.

5. **Post-increment/decrement fix** — `ensurePrefixForm()` was converting `x++` to `++x` unconditionally, breaking return-value semantics. Now uses dedicated `postIncrementMap`/`postDecrementMap` helpers for non-statement contexts. 2 tests unskipped (304 skipped, down from 306).

6. **Lambda persistence corruption fix** — `LambdaRuntime.initialize()` now catches `IOException` and `RuntimeException` from corrupt registries, logs a warning, and calls `resetAndRemoveAllPersistedFiles()` to recover. Previously threw `UncheckedIOException` poisoning all subsequent runs.

7. **Shared validation** — `MvelValidation.validateNotEmpty()` wired into both paths via `MVEL.compileExpression()` and `MVEL.executeExpression()`.

8. **Cross-path consistency testing** — 58 tests in `CrossPathConsistencyTest` covering arithmetic, type coercion, strings, null, boolean, ternary, comparisons, bitwise, collections, variables, method chains, and invalid syntax. All pass — both paths agree.

**Test counts:** 2266 total, 0 failures, 0 errors, 304 skipped.

**Compiled path failure categories (98 tests still skipped — 2 fewer after post-increment/decrement fix):**

| Category | Count | Root cause |
|----------|-------|-----------|
| Statement blocks | 45 | Compiled evaluator wraps in `return` — can't handle for/while/switch/try-catch/blocks |
| Block-body lambdas | 20 | Parser can't parse `x -> { ... }` syntax |
| Type inference | 11 | JavaParser type solver resolves `List.of()` to internal `ImmutableCollections.ListN` |
| Method references | 7 | Can't resolve `String::toUpperCase`, `foo::method` etc. |
| Null-safe `!.` | 4 | Not supported |
| MVEL compact-with/modify/with | 3 | Not supported |
| Variable assignment | 2 | In-expression `x = expr` unsolved |
| Cast conversions | 2 | `(String) x` and `(int) x` produce `incompatible types` |
| Other | 4 | String indexing, instanceof, list literal type, error message difference |

## Immediate Next Step

`work end` to land this branch, close #502, and advance the queue.

## Things to Watch Out For

**Lambda persistence corruption (FIXED).** `LambdaRuntime.initialize()` now auto-recovers from corrupt `lambda-registry.dat` — logs a warning and starts fresh. No manual deletion needed.

**`modify`/`with` ignore the target identifier.** Both execute their body as plain blocks. The tests work because body statements use fully qualified references (`foo.setName(...)`). In Drools, `modify(foo)` triggers fact update notifications — the interpreter doesn't integrate with the rule engine, so plain execution is correct here.

**`default` in switch is positional, not fallback.** If `default:` appears before a later matching `case`, the default fires first. Known alpha limitation.

**`unescapeJavaString` skips unicode (`\uXXXX`) and octal (`\0XX`) escapes.** Acceptable for alpha.

**`containsBlockSemicolon` doesn't skip comments.** A semicolon inside `// comment;` would trigger block routing. MVEL expressions rarely contain comments.

**Proxy thread safety (still open):** `createSAMProxy` in `MethodInvoker` creates one visitor and reuses it — not safe for parallel streams. Fix: create the visitor inside the invocation handler, not outside it.

**Mutable captured variables (still open):** The scoping model creates a snapshot — child `EvalContext` sees parent variables at lambda creation time. Java requires effectively-final captures; MVEL doesn't enforce this. Current semantics: snapshot. MVEL2 uses live-reference.

## Key Files

Interpreter code:
- `src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — the visitor (~30 visit methods, 1080 lines)
- `src/main/java/org/mvel3/interpreter/InterpretedLambda.java` — lambda representation
- `src/main/java/org/mvel3/interpreter/InterpretedMethodReference.java` — method reference representation
- `src/main/java/org/mvel3/interpreter/InterpretedEvaluator.java` — Evaluator wrapper for interpreted mode
- `src/main/java/org/mvel3/interpreter/EvalContext.java` — variable bindings with parent-child scoping
- `src/main/java/org/mvel3/interpreter/MethodInvoker.java` — reflection method resolution + SAM proxy creation
- `src/main/java/org/mvel3/interpreter/ArithmeticOps.java` — type coercion for arithmetic
- `src/main/java/org/mvel3/interpreter/PropertyResolver.java` — interface + Map/Reflective impls

Lambda persistence:
- `src/main/java/org/mvel3/lambdaextractor/LambdaRuntime.java` — singleton, reads/writes `lambda-registry.dat`
- `src/main/java/org/mvel3/lambdaextractor/RuntimeConfig.java` — config from system properties
- `src/main/java/org/mvel3/lambdaextractor/LambdaCatalog.java` — `applySnapshot()` where corruption hits

Exception hierarchy:
- `src/main/java/org/mvel3/MVELException.java` — base for all MVEL exceptions
- `src/main/java/org/mvel3/MVELParseException.java` — parse failures
- `src/main/java/org/mvel3/MVELCompilationException.java` — javac failures (wraps KieMemoryCompilerException)
- `src/main/java/org/mvel3/transpiler/MVELTranspilerException.java` — transpiler failures
- `src/main/java/org/mvel3/transpiler/SourcePositionMap.java` — cleans generated class refs from error messages

Shared validation:
- `src/main/java/org/mvel3/parser/antlr4/MvelValidation.java` — shared validation between both visitors

Public API:
- `src/main/java/org/mvel3/MVEL.java` — `MVEL.COMPILED` / `MVEL.INTERPRETED`, `containsBlockSemicolon()`, post-increment helpers

Tests:
- `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — 230 parameterized tests + 4 MVEL.eval tests
- `src/test/java/org/mvel3/MVELExceptionHierarchyTest.java` — exception hierarchy tests
- `src/test/java/org/mvel3/CrossPathConsistencyTest.java` — 58 cross-path parity tests
- `src/test/java/org/mvel3/parser/antlr4/MvelValidationTest.java` — shared validation tests

## References

- `docs/specs/feat-interpreter-spike/2026-12-02-interpreter-spike-design.md` — design spec
- `docs/blog/2026-12-02-mdp01-mvel3-interpreter-spike.md` — spike diary entry
- `docs/blog/2026-12-03-mdp01-interpreter-feature-completeness.md` — feature completeness diary
- `docs/specs/issue-502-error-detection-hardening/2026-12-03-error-detection-hardening-design.md` — design spec
- `docs/plans/2026-12-03-error-detection-hardening.md` — implementation plan
- `JOURNAL.md` — design journal
