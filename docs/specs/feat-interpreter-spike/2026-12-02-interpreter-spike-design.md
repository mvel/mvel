# MVEL3 Interpreter Spike — Design Spec

**Issue:** #481
**Branch:** `feat/interpreter-spike`
**Date:** 2026-12-02

## Goal

Build an interpreted execution mode for MVEL3 that evaluates expressions
directly from the ANTLR parse tree. The interpreter is a new ANTLR visitor
(`Mvel3InterpreterVisitor`) that walks the parse tree and returns `Object`
values instead of JavaParser AST nodes.

## Architecture

```
MVEL expression string
  → ANTLR4 Parser (shared)
  → ParseTree
  ├── [INTERPRETED] Mvel3InterpreterVisitor.visit(tree, evalContext) → Object
  │     └── PropertyResolver chain for property/method resolution
  └── [COMPILED]    Mvel3ToJavaParserVisitor → JavaParser AST → javac
```

Stateless visitor. All mutable state lives in `EvalContext`, passed through
visitor methods. Same parsed tree can be evaluated concurrently by different
threads with different contexts.

## Design Decisions

### D1: Execution model — Tree-walking ANTLR visitor

**Choice:** Tree-walking visitor over ANTLR parse tree contexts
**Alternatives:**
- Flat linked-list executor (MVEL2 style) — fights the ANTLR tree structure
- Self-evaluating nodes (BeanShell style) — ties evaluation to parser, no strategy swap
**Rationale:** ANTLR gives us a tree; the visitor pattern is the natural evaluation model.
The performance gap vs flat-list is closed by accessor caching, not execution model.
**Trade-offs:** Recursive visitor has call-stack overhead per node vs MVEL2's tight loop.

### D2: Property access — Pluggable resolver chain from day one

**Choice:** `PropertyResolver` interface with ordered resolver list on `EvalContext`
**Alternatives:**
- Hardcoded reflection (simpler spike, refactor later) — every visit method needs rework for JSON schema
- MVEL2-style accessor chain (fast but not pluggable) — locked to Java reflection
**Rationale:** Both compiled and interpreted modes need the same accessor abstraction.
JSON schema context slots in as a new resolver without touching the visitor. JEXL3's
resolver chain strategy combined with MVEL2's caching pattern (caching is post-spike).
**Trade-offs:** ~2 extra interfaces and 2 small classes beyond hardcoded approach.
**Sources:** JEXL3 Uberspect resolver chain, MVEL2 Accessor caching pattern

### D3: Thread safety — Stateless visitor with EvalContext

**Choice:** Visitor holds no mutable state; `EvalContext` is per-evaluation
**Alternatives:**
- Mutable visitor with reset() — simpler but not thread-safe
- Thread-local state — hidden coupling, harder to test
**Rationale:** BeanShell proved this works: pass callstack+interpreter as parameters,
never store in node fields. Enables concurrent evaluation of the same parsed expression.
**Trade-offs:** Every visit method takes an extra parameter (via EvalContext on visitor field set per-eval).

### D4: Error reporting — First-class with ANTLR source positions

**Choice:** Every error wraps with line, column, expression text, context snippet
**Alternatives:**
- Rethrow raw exceptions — loses MVEL source context
- Error codes — over-engineered for a spike
**Rationale:** This is the interpreter's natural advantage over the compiled path.
When evaluation fails, we're sitting on the ANTLR node that caused it.
**Trade-offs:** Slight overhead wrapping exceptions (negligible vs evaluation cost).

### D5: Arithmetic semantics — Java semantics matching compiled path

**Choice:** `int/int → int`, mixed int+double → double, BigDecimal when either operand is BigDecimal
**Alternatives:**
- MVEL2 semantics (int/int → double) — diverges from Java, surprises users
- Auto-overflow to BigInteger (BeanShell/JEXL3) — nice for scripting, doesn't match compiled path
**Rationale:** Compiled and interpreted must produce identical results.
**Trade-offs:** Silent integer overflow (standard Java behaviour). Auto-overflow
is a candidate for a future opt-in mode.

### D6: Testing — Unified test suite for both execution modes

**Choice:** Single set of test expressions run against both compiled and interpreted
paths, asserting identical results. TDD — tests written before implementation.
**Alternatives:**
- Separate test classes — drift risk, duplicate maintenance
- Interpreted-only tests — no parity guarantee
**Rationale:** The compiled path is the oracle. Any divergence is a bug.
**Trade-offs:** Some expressions may not be in spike scope for the interpreter
(control flow, MVEL-specific syntax) — these are excluded from the unified suite
until implemented.

## New Classes

### `org.mvel3.interpreter` package

| Class | Responsibility |
|---|---|
| `Mvel3InterpreterVisitor` | Extends `Mvel3ParserBaseVisitor<Object>`. ~12 visit methods for spike scope. |
| `EvalContext` | Variable bindings, resolver chain, error context. Created per-evaluation. |
| `PropertyResolver` | Interface: `Object resolve(Object target, String name)`, `boolean canResolve(Object target, String name)` |
| `ReflectivePropertyResolver` | Resolves via getter methods, then fields. Per-class member cache. |
| `MapPropertyResolver` | Resolves via `Map.get(key)` |
| `MethodInvoker` | Interface for method resolution + invocation. Spike: reflection-based. |
| `InterpreterException` | Wraps errors with ANTLR source position (line, column, expression text, snippet). |

### Entry point on `MVEL.java`

```java
public static Object eval(String expression, Map<String, Object> vars)
```

### Unified test

```java
// Base interface providing test expressions
public interface InterpreterCompilerParity {
    Object evalInterpreted(String expr, Map<String, Object> vars);
    Object evalCompiled(String expr, Map<String, Object> vars, Map<String, Type<?>> types);
}

// Test class runs each expression through both paths
public class Mvel3InterpreterTest implements InterpreterCompilerParity { ... }
```

## Visit Methods (Spike Scope)

| Context Class | Evaluates | Notes |
|---|---|---|
| `MvelStartContext` | Entry | Delegates to `mvelExpression` |
| `MvelExpressionContext` | Entry | Delegates to `expression` |
| `PrimaryExpressionContext` → `PrimaryContext` | Literals, identifiers, `(expr)` | Identifiers resolve from EvalContext |
| `LiteralContext` | int, long, float, double, string, boolean, null, BigDecimal, BigInteger | Parse token text to native types |
| `BinaryOperatorExpressionContext` | `+` `-` `*` `/` `%` `==` `!=` `<` `>` `<=` `>=` `&&` `\|\|` and string concat | Type coercion follows Java semantics |
| `UnaryOperatorExpressionContext` | `-` `!` `+` | |
| `MemberReferenceExpressionContext` | `expr.prop`, `expr.method(args)` | Through PropertyResolver chain |
| `MethodCallExpressionContext` | Bare `method(args)` | Static methods, context methods |
| `TernaryExpressionContext` | `cond ? a : b` | Short-circuit evaluation |

## Error Reporting

```
InterpreterException: Cannot access property 'name' on null
  at line 1, column 7 in expression: person.name
                                      -------^
```

`InterpreterException` captures: line, column, expression text, failing sub-expression,
original cause. No Java internals leak through.

## Not In Scope

- Control flow (if/else, for, while)
- MVEL-specific syntax (modify, with, null-safe, inline cast)
- Accessor caching (correctness first, then performance)
- JSON schema context type (next step after spike proves architecture)
- Compilation fallback or auto-promotion

## References

- [docs/interpreter-spike-brief.md] — original spike brief with motivation and prior research
- [MVEL2 MVELRuntime] — stack executor, accessor caching, MathProcessor patterns
- [JEXL3 Uberspect] — resolver chain strategy, register-based Frame
- [BeanShell Interpreter] — stateless AST nodes, layered overload resolution
- [#481] — tracking issue
