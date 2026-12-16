# Work Notes — mvel/mvel#667 Enum-to-EnumSet Rewriter

## 2026-12-16 — Implementation complete

**Branch:** `667-enum-to-enumset-rewriter`
**Status:** Done. All three capabilities implemented, reviewed, and tested.

### What was built

Three composable capabilities enabling `evidence([FLU: 0.6, COLD|ALLERGY: 0.3])` syntax:

1. **`|` between enum constants → `EnumSet.of()`** — operand-type-driven rewrite
   in MVELToJavaRewriter (pre-bottom-up chain walk) and Mvel3InterpreterVisitor
   (runtime type check). Works everywhere, not just map keys.

2. **Target-type-aware map literals** — `rewriteChildren(mapExpr)` added to
   MapCreationLiteralExpression case so key expressions are processed before
   Map.of() conversion. `maybeCoerceMapEnumKeys` wraps bare enum keys via
   sibling inference with method parameter type fallback.

3. **Interpreter map content coercion** — `MethodInvoker.coerceMapEnumKeysIfNeeded`
   inspects generic parameter types and wraps enum keys at dispatch time.

### Known limitation

Inline construction + operator dispatch in a single expression
(`evidence([...]) + evidence([...]`)`) hits a JavaParser type solver bug
("Equivalent types" ISE on `Map.of()` with parameterized EnumSet keys).
The generated Java is correct — javac compiles it. The workaround catches
the specific ISE message. Practical impact: users assign to typed variables
first, then operate, which is the existing pattern.

### Tests

20 TCK tests (13 new) covering compiled and interpreted modes. 1 pre-existing
failure in OperatorTest#unregisteredOperatorError (unrelated).

### Next in queue

mvel/mvel#624 — lazy-iterable-type-syntax (M/High). Topic change — fresh
session recommended.
