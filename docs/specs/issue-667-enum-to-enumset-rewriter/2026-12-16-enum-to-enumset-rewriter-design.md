# Enum-to-EnumSet Rewriter — Design Spec

**Issue:** mvel/mvel#667
**Parent:** mvel/mvel#655 (Dempster-Shafer BeliefMass)
**Epic:** mvel/mvel#648 (fuzzy and imperfect reasoning)
**Depends on:** #655 (MassFunction type), #611 (convention-based operator overloading)
**Branch:** 667-enum-to-enumset-rewriter
**Date:** 2026-12-16
**Decisions:** `specs/667-enum-to-enumset-rewriter/decisions.md` (D1–D7)

## Summary

Enable MVEL construction syntax for `MassFunction` and any type accepting
`Map<EnumSet<T>, V>`:

```mvel
evidence([FLU: 0.6, COLD|ALLERGY: 0.3])
```

instead of the verbose Java:

```java
MassFunction.evidence(Map.of(
    EnumSet.of(Disease.FLU), 0.6,
    EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3))
```

This is delivered as three orthogonal capabilities that compose:

1. **`|` between enum constants → `EnumSet.of()`** — operand-type-driven, works everywhere
2. **Bare enum → `EnumSet.of(enum)` coercion** — target-type-driven, in typed contexts
3. **Target-type-aware map literal rewriting** — call-site interception at method arguments and typed declarations

Each capability is independently useful. Together they produce the desired syntax.

## Architectural Context

### Current State

`MassFunction<T extends Enum<T>>` stores masses as `Map<EnumSet<T>, Double>`.
The `evidence()` factory takes `Map<EnumSet<T>, Double>`. Operators (`+` for
Dempster combination, `~discount`) and hash-tag queries (`#belief`, `#plausibility`)
already work via the convention resolver and hash-tag dispatch. What's missing
is inline construction within MVEL expressions.

### Map Literal Pipeline (Before)

```
[k1: v1, k2: v2]
  → ANTLR4 mapCreationLiteral
  → MapCreationLiteralExpression (JavaParser AST)
  → MVELToJavaRewriter.rewriteNode()
  → Map.of(k1, v1, k2, v2)       ← no type awareness
```

### Map Literal Pipeline (After)

```
evidence([FLU: 0.6, COLD|ALLERGY: 0.3])
  → ANTLR4 mapCreationLiteral inside methodCall
  → MapCreationLiteralExpression as argument to MethodCallExpr
  → MVELToJavaRewriter: resolve method param type → Map<EnumSet<T>, Double>
  → Rewrite keys: FLU → EnumSet.of(FLU), COLD|ALLERGY already EnumSet.of(COLD,ALLERGY)
  → Map.of(EnumSet.of(FLU), 0.6, EnumSet.of(COLD, ALLERGY), 0.3)
```

## Capability 1: `|` Between Enum Constants → EnumSet

### Design Rationale

In Java, `Disease.FLU | Disease.COLD` is a **compile error** — the `|` operator
is defined only for integral types, and enum constants don't auto-unbox. MVEL fills
this error slot with a useful operation: `EnumSet.of(A, B)`.

This is operand-type-driven (D2). When both operands of `|` resolve to enum
constants of the same `T extends Enum<T>`, the result is always `EnumSet.of(A, B)`.
No target type context is needed.

### Transpiler (MVELToJavaRewriter)

When encountering a `BinaryExpr` with `BINARY_OR`:

1. Resolve both operand types via JavaParser's type solver
2. If both are enum constants of the same `T extends Enum<T>`:
   a. Walk the full `|` chain (since `A|B|C` parses as `(A|B)|C`) to collect
      all leaf enum constants
   b. Emit a single `EnumSet.of(A, B, C)` with `java.util.EnumSet` import
3. If operands are not both enum constants, leave as standard `BinaryExpr(BINARY_OR)`

Chain walking (D5): scan left-recursively through nested `BinaryExpr(BINARY_OR)` nodes,
collecting all leaf expressions. Verify all leaves resolve to the same enum type.
Produce one `EnumSet.of(...)` call rather than nested calls.

Edge cases:
- Mixed types (`FLU | 1`): left is enum, right is int — not both enums, falls through
  to standard `|` (which will fail Java compilation, correctly)
- Different enum types (`Disease.FLU | Symptom.COUGH`): different declaring classes —
  not the same `T`, falls through (compile error, correctly)
- Already-resolved EnumSet on left (`enumSetVar | FLU`): not a leaf enum constant on
  left — falls through. Users can call `EnumSet.copyOf()` and `add()` explicitly.

### Interpreter (Mvel3InterpreterVisitor)

In `visitBinaryOperatorExpression`, case `"|"`, before `bitwiseOr(left, right)`:

1. Check: are both operands `Enum` instances with the same `getDeclaringClass()`?
2. If yes: return `EnumSet.of(left, right)`
3. Chaining: if left is an `EnumSet` and right is an `Enum` whose declaring class
   matches the EnumSet's element type, copy and add:
   ```java
   EnumSet<T> copy = EnumSet.copyOf((EnumSet<T>) left);
   copy.add((T) right);
   return copy;
   ```
4. Otherwise: fall through to `bitwiseOr(left, right)`

### Generated Code

```mvel
// MVEL input
var symptoms = FLU|COLD|ALLERGY
```
```java
// Generated Java
EnumSet<Disease> symptoms = EnumSet.of(Disease.FLU, Disease.COLD, Disease.ALLERGY);
```

```mvel
// MVEL input — instance method with compound hypothesis
evidence.belief(FLU|COLD)
```
```java
// Generated Java
evidence.belief(EnumSet.of(Disease.FLU, Disease.COLD))
```

## Capability 3: Target-Type-Aware Map Literals

### Design Rationale

The map literal rewriter currently produces `Map.of(k1, v1, ...)` with no knowledge
of the target type (what `Map<K, V>` the literal is being assigned to or passed as).
Target type information flows naturally at two sites: method call arguments (from the
method's parameter type) and variable declarations (from the declared type). Call-site
interception (D3) handles both without refactoring the rewrite pipeline.

### Transpiler — Method Call Arguments

When rewriting a `MethodCallExpr` in `MVELToJavaRewriter`:

1. Resolve the method via JavaParser's type solver to get `ResolvedMethodDeclaration`
2. For each argument position:
   a. If the argument is a `MapCreationLiteralExpression`:
      - Get the parameter's `ResolvedType` at that position
      - If it's a `ResolvedReferenceType` for `Map` with type arguments `[K, V]`:
        - Rewrite each map entry's key with target type `K`
        - Rewrite each map entry's value with target type `V`
      - If not a typed Map, fall through to the existing untyped rewrite
   b. If the argument is not a map literal, process normally

The key rewriting is where Capability 2 plugs in (see next section).

### Transpiler — Variable Declarations

When rewriting a `VariableDeclarator` where the initializer is a
`MapCreationLiteralExpression` and the declared type is an explicit `Map<K, V>`:

1. Extract `K` and `V` from the declared type
2. Apply the same key/value coercion as for method arguments

For `var` declarations (no explicit type), the existing untyped path applies.

### Interpreter — Method Dispatch Coercion

At method dispatch, after evaluating arguments but before invoking:

1. Get `Method.getGenericParameterTypes()` for the resolved method
2. For each parameter that is a `ParameterizedType`:
   a. If raw type is `Map` and first type argument is a `ParameterizedType`
      whose raw type is `EnumSet`:
      - Check if the actual argument is a `Map` with bare enum keys
      - If so, create a new `LinkedHashMap` with keys wrapped in `EnumSet.of()`
      - Replace the argument with the coerced map
3. Cache the coercion decision: `Map<Method, int[]>` mapping methods to the
   parameter indices that need map key coercion. Populated on first call,
   reused thereafter.

## Capability 2: Bare Enum → EnumSet Coercion

### Design Rationale

When a bare enum constant `T` appears in a position where `EnumSet<T>` is
expected, wrap it in `EnumSet.of()`. This is a type coercion analogous to
`int` → `long`. It requires target type information, which Capability 3
provides at call sites (D4).

### Transpiler

During the call-site map literal rewriting (Capability 3), when processing
a map entry key with target type `EnumSet<T>`:

1. If the key expression resolves to an enum constant of type `T`:
   - Replace with `MethodCallExpr("EnumSet.of", key)`
2. If the key is already an `EnumSet.of(...)` (from Capability 1's `|` rewrite):
   - Leave unchanged
3. Otherwise: leave unchanged (may produce a compile error from javac, which
   is correct — the key type doesn't match)

### Interpreter

Handled by Capability 3's method dispatch coercion. When iterating a Map's
keys to coerce them:

1. If a key is an `Enum` instance: wrap in `EnumSet.of(key)`
2. If a key is already an `EnumSet`: leave unchanged

### Generated Code — Full Composition

```mvel
// MVEL input
import static org.mvel3.imperfect.MassFunction.*;
import static org.mvel3.tck.DempsterShaferTest.Disease.*;

var sensor1 = evidence([FLU: 0.6, COLD|ALLERGY: 0.3]);
var sensor2 = evidence([FLU: 0.4, COLD: 0.4]);
var combined = sensor1 + sensor2;
var fluBelief = combined#belief(FLU);
var compoundBelief = combined.belief(FLU|COLD);
```
```java
// Generated Java
MassFunction sensor1 = MassFunction.evidence(Map.of(
    EnumSet.of(Disease.FLU), 0.6,
    EnumSet.of(Disease.COLD, Disease.ALLERGY), 0.3));
MassFunction sensor2 = MassFunction.evidence(Map.of(
    EnumSet.of(Disease.FLU), 0.4,
    EnumSet.of(Disease.COLD), 0.4));
MassFunction combined = MassFunction.combine(sensor1, sensor2);
double fluBelief = MassFunction.belief(combined, Disease.FLU);
double compoundBelief = combined.belief(EnumSet.of(Disease.FLU, Disease.COLD));
```

## Scope (D7)

**In scope:**
- `|` between enum constants → `EnumSet.of()` everywhere
- Target-type-aware map literal rewriting at method argument positions
- Target-type-aware map literal rewriting at explicitly-typed variable declarations
- Enum → EnumSet coercion in map literal keys with type context
- Sibling inference: when a map literal has EnumSet keys (from `|` rewrite),
  bare enum keys of the same type are auto-wrapped in `EnumSet.of()`
- Interpreter equivalents for all three capabilities

**Out of scope:**
- Return position type inference (`return [FLU: 0.6]`)
- General map literal type inference beyond enum→EnumSet (e.g., int→BigDecimal
  in map values) — the infrastructure supports it but only enum→EnumSet is wired

## Testing Strategy

### Capability 1 Tests — `|` → EnumSet

**Transpiler (`MVELTranspilerTest`):**
- `FLU|COLD` generates `EnumSet.of(Disease.FLU, Disease.COLD)`
- `FLU|COLD|ALLERGY` generates single `EnumSet.of(...)` with three constants
- `1|2` remains `1 | 2` (non-enum, standard bitwise OR)

**TCK (`MVELCompilerTest` / `DempsterShaferTest`):**
- `FLU|COLD` evaluates to `EnumSet.of(FLU, COLD)` — both compiled and interpreted
- `mf.belief(FLU|COLD)` resolves `belief(EnumSet<T>)` overload, returns correct value
- `|` between integers remains bitwise OR

### Capability 3+2 Tests — Typed Map Literals With Enum Coercion

**Transpiler:**
- `evidence([FLU: 0.6, COLD|ALLERGY: 0.3])` generates
  `MassFunction.evidence(Map.of(EnumSet.of(...), 0.6, EnumSet.of(...), 0.3))`
- Bare enum key `FLU` is wrapped; `|` key `COLD|ALLERGY` is left as-is

**TCK:**
- `evidence([FLU: 0.6, COLD|ALLERGY: 0.3])` produces correct MassFunction —
  both compiled and interpreted
- Remainder mass: `evidence([FLU: 0.6])` assigns 0.4 to the full frame
- Query constructed value: `evidence([FLU: 0.6])#belief(FLU)` returns 0.6
- Typed declaration: `Map<EnumSet<Disease>, Double> m = [FLU: 0.6]` compiles and runs

### Integration Tests

Themed medical diagnosis scenarios extending DempsterShaferTest:

- Sensor fusion with inline construction:
  `evidence([FLU: 0.6]) + evidence([FLU: 0.4, COLD: 0.4])` — combine and verify beliefs
- Discount: `evidence([FLU: 0.8]) ~discount 0.5` — construct and discount inline
- Full pipeline: construct, combine, discount, query — all in one expression
- Compound hypothesis query: `evidence([FLU: 0.6, COLD: 0.3]).belief(FLU|COLD)`

## Implementation Order

1. **Capability 1** — `|` → EnumSet in transpiler + interpreter, with unit and TCK tests
2. **Capability 3** — call-site map literal type flow in transpiler + interpreter
3. **Capability 2** — enum → EnumSet coercion wired into Capability 3, with tests
4. **Integration tests** — full composition exercising all three capabilities

## References

- [Issue #667](https://github.com/mvel/mvel/issues/667) — enum-to-EnumSet rewriter
- [Issue #655](https://github.com/mvel/mvel/issues/655) — Dempster-Shafer BeliefMass (parent)
- [Issue #611](https://github.com/mvel/mvel/issues/611) — imperfect reasoning operators (grandparent)
- `decisions.md` — D1–D7 decision records
- `MassFunction.java` — the type whose construction this enables
- `MVELToJavaRewriter.java` — where Capabilities 1 and 3 are implemented
- `Mvel3InterpreterVisitor.java` — interpreter equivalents
- `DempsterShaferTest.java` — existing tests showing current Java construction
- `docs/specs/issue-611-imperfect-reasoning/` — parent design spec
