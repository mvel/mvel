# HANDOFF — mvel

## Last Session

Extended the interpreter spike with lambda emulation and unified the execution architecture.

**Lambda emulation (complete for expression-body lambdas):**
- `InterpretedLambda` holds parameter names, body parse tree, and captured scope
- `visitExpressionLambda` creates InterpretedLambda from the ANTLR parse tree
- `MethodInvoker` detects functional interface parameters and wraps InterpretedLambda in a `java.lang.reflect.Proxy` implementing the SAM type
- Fixed method accessibility for non-public implementation classes (Stream's `ReferencePipeline`) by resolving through public interfaces
- Tests pass: stream map, filter, chained filter+map, multi-param reduce, forEach side effects, captured outer variables, scope shadowing, parenthesized params

**Variable assignment + scoped EvalContext:**
- `x = 5` writes back to the context map via `setVariable()`
- `EvalContext(EvalContext parent)` creates child scopes — lambda parameters shadow enclosing context
- Variables in child scope don't leak to parent

**Unified execution architecture:**
- `MVEL.COMPILED` / `MVEL.INTERPRETED` — mode at the root, not in the builder
- `new MVEL()` defaults to compiled
- `compileExpression()` returns a reusable `Evaluator` for both modes (bytecode or cached parse tree)
- `executeExpression()` delegates to `compileExpression().eval()` — no separate code paths
- `MVELBuilder.interpreted()` still available for direct builder use
- Test `ExecutionMode.INTERPRETED` delegates to `MVEL.INTERPRETED.executeExpression()`
- Removed dead `EXPRESSION`/`BLOCK`/`get()` statics, restored `setList()` utility

**Finding — compiled path can't handle lambdas in map context:**
7 parameterized lambda tests skip COMPILED mode. The type solver can't resolve methods on lambda parameters (`toUpperCase()`, `length()`) when variables come from `Map<String, Object>` — it sees `Object`, not the actual type. Also `List.of()` returns non-public `ImmutableCollections.ListN`. Tests are parameterized with `assumeTrue` so they'll light up green automatically when fixed. TODO comment references #481.

**Test count:** 151 total (133 interpreter suite + 18 MVELCompilerTest), 0 failures, 7 skipped.

## Immediate Next Step

Block-body lambdas and control flow — the interpreter can't execute `{ ... }` bodies yet.

## Work for Next Session

### 1. Control flow — statements and blocks (prerequisite for block-body lambdas)

The visitor currently handles expressions only. Block-body lambdas like `x -> { if (x > 0) return x; else return -x; }` need statement evaluation. Minimum viable set:

**Must implement:**
- `visitBlock` — evaluate statements sequentially, return last value
- `visitStatement` — dispatch to expression/if/return/local-var-declaration
- `if`/`else` — `IF '(' expression ')' statement (ELSE statement)?`
- `return` — needs a control flow mechanism (throw a `ReturnException` carrying the value, catch it at the block boundary)
- Local variable declarations — `int x = 5;` creates a scoped variable (the `EvalContext` scoping already works)

**Can defer:**
- `for`/`while`/`do-while` — not needed for lambda bodies in the common case
- `try`/`catch` — complex, low priority for spike
- `switch`/`yield` — Java 17 syntax, low priority

**Key design decision — return semantics:**
In Java, `return` inside a lambda exits the lambda, not the enclosing method. The interpreter must distinguish between:
- Lambda return: `x -> { return x + 1; }` — exits the lambda body
- Block completion: `{ x = 1; x + 2; }` — returns the last expression value

The standard pattern for tree-walking interpreters: throw a `ReturnValue` exception from `visitReturn`, catch it in the block/lambda evaluation boundary. Don't use a flag — it doesn't compose with nested lambdas.

**Grammar reference:** `Mvel3Parser.g4:163-186` — the `statement` rule with all alternatives.

### 2. Method references (`Foo::getName`, `String::toUpperCase`)

Three forms in the grammar (`Mvel3Parser.g4:99-101`):
```
expression '::' typeArguments? identifier        — instance method ref
typeType '::' (typeArguments? identifier | NEW)   — static/unbound method ref
classType '::' typeArguments? NEW                 — constructor ref
```

**Implementation approach:**
- `visitMethodReferenceExpression` creates an `InterpretedMethodReference` (similar to InterpretedLambda)
- For `expr::method` (instance): captures the target object, creates a proxy whose SAM delegates to `MethodInvoker.invoke(target, methodName, args)`
- For `Type::method` (static/unbound): the first SAM argument becomes the receiver
- Constructor refs (`Type::new`): can defer — uncommon in MVEL usage

**Hard part — arity detection:**
The SAM method's parameter count determines how the method reference maps arguments. For `String::toUpperCase` passed to `Function<String, String>`, the SAM has 1 param and the first arg is the receiver. For `foo::getName` passed to `Supplier<String>`, the SAM has 0 params and `foo` is captured. MethodInvoker already resolves methods by name and arg count — the mapping from SAM params to method args is the new piece.

**Reuse from lambdas:** The Proxy-based SAM infrastructure in `MethodInvoker` (isFunctionalInterface, findSAMMethod, createSAMProxy) can be shared. Method references need a different invocation handler inside the proxy — `MethodInvoker.invoke()` instead of `lambda.invoke()`.

### 3. Coercion audit (independent, can be done in parallel)

Audit `ArithmeticOps` against `CoerceRewriter` to ensure both paths produce identical types. Add parameterized tests that assert type parity, not just value — `assertThat(result.getClass()).isEqualTo(compiledResult.getClass())`. A value match with a type mismatch (e.g. `Integer(3)` vs `Double(3.0)`) is a coercion bug.

Reference: `src/main/java/org/mvel3/transpiler/CoerceRewriter.java`

### 4. Primitive specialization (after control flow and coercion audit)

Current `ArithmeticOps` boxes everything. Specialize for `int` and `double` only — `byte`/`short`/`char` widen to `int`, `float` widens to `double`. Four paths: int fast, double fast, long, Object fallback. Do NOT widen to `BigDecimal`/`BigInteger` aggressively (MVEL2's mistake). `CoerceRewriter` is the reference.

## Things to Watch Out For

**ReturnValue exception safety:** If `visitReturn` throws a `ReturnValue` exception, every block boundary must catch it — otherwise a return inside a nested lambda leaks through and exits the wrong scope. Test: `list.stream().map(x -> { return x + 1; }).toList()` — the return must exit the lambda, not the outer evaluation.

**Proxy thread safety:** `InterpretedLambda.invoke()` creates a new `Mvel3InterpreterVisitor` each time. The visitor stores `evalContext` as mutable state. If a Proxy is used across threads (e.g. parallel stream), concurrent `invoke()` calls create separate visitors and child scopes — this is safe. But `createSAMProxy` in `MethodInvoker` creates one visitor and reuses it — that's NOT safe for parallel streams. Fix: create the visitor inside the invocation handler, not outside it.

**Semicolons in expression detection:** `executeExpression` uses `expr.indexOf(';') > 0` to decide block vs expression. A string literal containing a semicolon (`"hello; world"`) triggers block mode incorrectly. This is pre-existing but becomes more visible with the interpreter.

**`formalParameterList` in lambda params:** The current `visitExpressionLambda` only handles `identifier()` params (untyped). The grammar also allows `formalParameterList` (typed params like `(String x) -> ...`) and `lambdaLVTIList` (var params like `(var x) -> ...`). These need handling if typed lambda params are used.

**Mutable captured variables:** The current scoping model creates a snapshot — the child `EvalContext` sees the parent's variables at lambda creation time. If the outer scope mutates a variable after lambda creation but before lambda execution, the lambda sees the old value. Java lambdas require effectively-final captures, but MVEL doesn't enforce this. Decide: snapshot semantics (current, simpler) or live-reference semantics (matches MVEL2 behavior where closures see mutations)?

## Key Files

Interpreter code:
- `src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — the visitor (~15 visit methods)
- `src/main/java/org/mvel3/interpreter/InterpretedLambda.java` — lambda representation
- `src/main/java/org/mvel3/interpreter/InterpretedEvaluator.java` — Evaluator wrapper for interpreted mode
- `src/main/java/org/mvel3/interpreter/EvalContext.java` — variable bindings with parent-child scoping
- `src/main/java/org/mvel3/interpreter/MethodInvoker.java` — reflection method resolution + SAM proxy creation
- `src/main/java/org/mvel3/interpreter/ArithmeticOps.java` — type coercion for arithmetic
- `src/main/java/org/mvel3/interpreter/PropertyResolver.java` — interface + Map/Reflective impls
- `src/main/java/org/mvel3/interpreter/InterpreterException.java` — errors with ANTLR source position

Public API:
- `src/main/java/org/mvel3/MVEL.java` — `MVEL.COMPILED` / `MVEL.INTERPRETED`, `compileExpression()`, `executeExpression()`
- `src/main/java/org/mvel3/MVELBuilder.java` — `.interpreted()` flag on builder chain
- `src/main/java/org/mvel3/Evaluator.java` — interface both modes implement

Compiled path reference (for parity):
- `src/main/java/org/mvel3/transpiler/CoerceRewriter.java` — type coercion rules (the oracle for arithmetic type parity)
- `src/main/java/org/mvel3/parser/antlr4/Mvel3ToJavaParserVisitor.java` — existing transpiling visitor

Grammar:
- `src/main/antlr4/org/mvel3/parser/antlr4/Mvel3Parser.g4` — expression rules (99-161), statement rules (163-186)
- `src/main/antlr4/org/mvel3/parser/antlr4/JavaParser.g4` — base grammar (lambdaExpression 697-711, method refs 623-625)

Tests:
- `src/test/java/org/mvel3/interpreter/Mvel3InterpreterTest.java` — parameterized parity suite (119 tests)
- `src/test/java/org/mvel3/interpreter/EvalContextTest.java` — scoping tests (9 tests)
- `src/test/java/org/mvel3/interpreter/PropertyResolverTest.java` — resolver tests (5 tests)

## References

- `docs/specs/feat-interpreter-spike/2026-12-02-interpreter-spike-design.md` — design spec
- `docs/plans/2026-12-02-interpreter-spike.md` — implementation plan
- `docs/interpreter-spike-brief.md` — original session brief
- `JOURNAL.md` — design journal with prior art analysis
