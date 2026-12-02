# Design Journal — feat/interpreter-spike

## 2026-12-02 — Interpreter spike: from research to 100 green tests

### What we built

A tree-walking interpreter over the ANTLR parse tree — `Mvel3InterpreterVisitor`
— that evaluates MVEL expressions directly without transpiling to Java or
invoking javac. Entry point: `MVEL.eval("expr", vars)`.

Covers all 8 spike expression types: literals, variable access, arithmetic,
comparison, logical, unary, ternary, property access, method calls, and string
concatenation. 100 parameterized tests (each runs as COMPILED and INTERPRETED)
all pass.

### Key design decisions

**Pluggable property resolver chain.** Property access goes through a
`PropertyResolver` interface with an ordered resolver list — `MapPropertyResolver`
then `ReflectivePropertyResolver`. This is the abstraction both compiled and
interpreted modes will share. JSON schema resolver slots in later without
touching the visitor. This was driven by the need to work directly on JSON
data — the interpreter shouldn't require mapping to Java types.

**Stateless visitor.** All mutable state lives in `EvalContext`, not on the
visitor. Same parsed tree can be evaluated concurrently by different threads.
Informed by BeanShell's approach (pass callstack+interpreter as parameters,
never store in node fields).

**Java arithmetic semantics.** int/int stays int, mixed widens to double,
BigDecimal when either operand is BigDecimal. Matches the compiled path exactly.

### Prior art deep dive

Researched MVEL2, JEXL3, and BeanShell in depth:

- **MVEL2's key insight:** accessor caching (resolve once, reuse forever) is
  the performance differentiator, not the execution model. The flat linked-list
  executor was tightly coupled to its custom parser — not reusable, but the
  caching pattern transfers.
- **JEXL3's key insight:** pluggable resolver chain strategy for property access.
  But monomorphic inline cache (one accessor per AST node) and all-boxing
  architecture are the main performance killers (~67K ops/s).
- **BeanShell's key insight:** stateless AST nodes with evaluation context
  passed as parameters. Thread-safe re-entrancy without synchronization.

### What's next — lambdas (the hard part)

The interpreter needs lambda emulation. In the compiled path, `(x) -> x + 1`
becomes a real Java lambda via javac. The interpreter needs to:
1. Create an `InterpretedLambda` holding parameter names + body parse tree
2. When passed to a method expecting a functional interface, create a
   `java.lang.reflect.Proxy` implementing the SAM
3. The proxy delegates to the interpreter for the body

Key realisation during design: generics are NOT a limitation. The interpreter
works with runtime values and type erasure means generics are already gone.
The proxy's `apply(Object)` receives concrete objects — no generic inference
needed. The boundaries may be further out than initially assumed.

Going straight at lambdas next session to find the real walls early.
