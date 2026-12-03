# HANDOFF — mvel

## Last Session

Completed #499 — parameterize interpreted-only tests for compiled path parity. Branch: `issue-499-parameterize-tests`.

**What was done:**
- Converted 158 `@Test` methods to `@ParameterizedTest @EnumSource(ExecutionMode.class)` in `Mvel3InterpreterTest.java`
- 4 `MVEL.eval()` API tests remain as `@Test` (they test a specific convenience API, not execution mode parity)
- Of the 158 newly parameterized tests: 58 pass on both paths, 100 skip on COMPILED via `assumeTrue` with categorized reasons
- Created #502 for error detection hardening across both paths
- Discovered lambda-registry.dat corruption issue (documented in #502)

**Test counts:** 464 total test cases (230 parameterized × 2 modes + 4 `@Test`), 356 passed, 108 skipped, 0 failures, 0 errors.

**Compiled path failure categories (100 tests skipped):**

| Category | Count | Root cause |
|----------|-------|-----------|
| Statement blocks | 48 | Compiled evaluator wraps in `return` — can't handle for/while/switch/try-catch/blocks |
| Block-body lambdas | 20 | Parser can't parse `x -> { ... }` syntax |
| Type inference | 11 | JavaParser type solver resolves `List.of()` to internal `ImmutableCollections.ListN` |
| Method references | 7 | Can't resolve `String::toUpperCase`, `foo::method` etc. |
| Null-safe `!.` | 4 | Not supported (but 4 null-safe tests DO pass on COMPILED — the ones where the target is non-null) |
| MVEL compact-with/modify/with | 3 | Not supported |
| Variable assignment | 2 | In-expression `x = expr` unsolved |
| Cast conversions | 2 | `(String) x` and `(int) x` produce `incompatible types` |
| Post-increment/decrement | 2 | Returns new value instead of old (bug) |
| Other | 1 each | String indexing `s[0]`, instanceof type check, list literal type, error message difference |

## Immediate Next Step

`work end` to land this branch on main and close #499. Then start #502 in a new session.

## Upcoming Work

- **#502 — hardening: error detection quality across compiled and interpreted paths.** TDD approach: write tests that assert the compiled path throws clear exceptions for unsupported constructs, then fix the transpiler to detect them early. Also explore cross-path consistency for invalid input that might be silently accepted. Fix post-increment/decrement bug. Fix lambda persistence corruption.

## Things to Watch Out For

**Lambda persistence corruption.** The compiled path's `LambdaRuntime` persists a `lambda-registry.dat` at `target/generated-classes/mvel/lambda-registry.dat`. When compiled expressions error during a test run, the snapshot can contain corrupted method declaration strings. Subsequent runs read the corrupted snapshot and ALL compiled tests fail with `ParseProblemException: Found "x" <IDENTIFIER>`. **Workaround:** delete the file. This needs a proper fix in #502.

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

Public API:
- `src/main/java/org/mvel3/MVEL.java` — `MVEL.COMPILED` / `MVEL.INTERPRETED`, `containsBlockSemicolon()`

Tests:
- `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — 230 parameterized tests + 4 MVEL.eval tests

## References

- `docs/specs/feat-interpreter-spike/2026-12-02-interpreter-spike-design.md` — design spec
- `docs/blog/2026-12-02-mdp01-mvel3-interpreter-spike.md` — spike diary entry
- `docs/blog/2026-12-03-mdp01-interpreter-feature-completeness.md` — feature completeness diary
- `JOURNAL.md` — design journal
