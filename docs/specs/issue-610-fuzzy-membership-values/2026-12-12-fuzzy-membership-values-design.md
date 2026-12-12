# Design: Fuzzy Membership Values as First-Class Type

**Issue:** #610
**Branch:** issue-610-fuzzy-membership-values
**Date:** 2026-12-12

## Overview

Add fuzzy membership values to MVEL3 as the first imperfect reasoning formalism.
A fuzzy value represents a membership degree in [0.0, 1.0] produced by evaluating
a crisp input against a membership function. The `#` modifier provides the
evaluation syntax (`temperature#hot`), and fuzzy operators (AND=min, OR=max,
NOT=1-x) are dispatched by extending the OverloadRewriter to handle logical
operators for the first time, plus adding a new unary overload path for `!`.

## Package

`org.mvel3.imperfect` — encompasses all imperfect reasoning formalisms. Fuzzy is
the first; #611 adds probability, certainty factors, and belief functions to the
same package.

## Core Type

```java
package org.mvel3.imperfect;

public record FuzzyValue(double degree, String setName)
        implements Comparable<FuzzyValue> {

    public FuzzyValue {
        if (!(degree >= 0.0 && degree <= 1.0)) {   // catches NaN, -Inf, +Inf, and out-of-range
            throw new IllegalArgumentException(
                "Fuzzy degree must be in [0.0, 1.0], got: " + degree);
        }
    }

    // --- Fuzzy algebra ---

    public static FuzzyValue and(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.min(a.degree, b.degree), null);
    }

    public static FuzzyValue or(FuzzyValue a, FuzzyValue b) {
        return new FuzzyValue(Math.max(a.degree, b.degree), null);
    }

    public static FuzzyValue not(FuzzyValue v) {
        return new FuzzyValue(1.0 - v.degree, null);
    }

    // --- Comparison ---

    @Override
    public int compareTo(FuzzyValue other) {
        return Double.compare(this.degree, other.degree);
    }
}
```

**NaN rejection:** The negated form `!(degree >= 0.0 && degree <= 1.0)` is
required, not `degree < 0.0 || degree > 1.0`. Per IEEE 754, all comparisons
involving NaN return `false`, so `NaN < 0.0 || NaN > 1.0` evaluates to
`false || false = false`, admitting NaN silently. The negated form makes
`NaN >= 0.0` → `false`, causing the whole expression to be `true` and
correctly throwing.

**`setName` semantics:** The set name identifies which fuzzy set produced this
value. It is a semantic identifier, not just debugging metadata — `FuzzyValue(0.7,
"hot")` and `FuzzyValue(0.7, "warm")` represent membership in different sets and
are intentionally unequal. Record-based equality on all components (degree +
setName) is correct for Drools working memory, where the same degree from
different sets must not be deduplicated. Computed values from operators have
`null` setName — all computed values with the same degree are equal.

**Degree universality:** Degrees are universal within the fuzzy formalism — a
FuzzyValue from temperature-hot can AND with one from humidity-high. Cross-formalism
mixing (fuzzy AND probability) is a #611 concern, enforced by distinct types (see
§Forward Compatibility with #611).

## Membership Functions

### Interface

```java
package org.mvel3.imperfect;

public interface MembershipFunction {
    double evaluate(BigDecimal crispValue);
    String name();
    default UnitType<?> unit() { return null; }
}
```

The optional `unit()` method declares the unit the function's parameters are
defined in. When non-null, `FuzzyOps.evaluate()` converts the input quantity
to this unit before evaluation. When null, the SI value is used directly.

### AbstractMembershipFunction

```java
package org.mvel3.imperfect;

public abstract class AbstractMembershipFunction implements MembershipFunction {
    private final String name;
    private final UnitType<?> unit;

    protected AbstractMembershipFunction(String name) {
        this(name, null);
    }

    protected AbstractMembershipFunction(String name, UnitType<?> unit) {
        this.name = name;
        this.unit = unit;
    }

    @Override
    public final double evaluate(BigDecimal crispValue) {
        if (crispValue == null) return 0.0;
        double v = crispValue.doubleValue();
        if (Double.isNaN(v)) return 0.0;
        return Math.max(0.0, Math.min(1.0, computeDegree(v)));
    }

    protected abstract double computeDegree(double value);

    @Override public String name() { return name; }
    @Override public UnitType<?> unit() { return unit; }
}
```

Responsibilities:
- Stores name and optional unit
- Clamps output to [0.0, 1.0]
- Handles null input (returns 0.0) and NaN (returns 0.0)
- Delegates to `computeDegree()` for shape-specific logic

### Built-in Shapes

Standard membership function shapes, parameterised at construction:

| Class | Shape | Parameters |
|-------|-------|------------|
| `TriangularMembership` | Triangle | left, center, right |
| `TrapezoidalMembership` | Trapezoid | left, leftPlateau, rightPlateau, right |
| `GaussianMembership` | Bell curve | center, sigma |
| `SigmoidMembership` | S-curve | center, slope |

Each extends `AbstractMembershipFunction`.

### User-Defined Sets

Static sets — Java classes with explicit unit:
```java
public class HotSet extends TrapezoidalMembership {
    public HotSet() {
        super("hot", Celsius.INSTANCE, 25, 30, 100, 100);
    }
}
```

Parameters are in the declared unit (Celsius). `FuzzyOps.evaluate()` converts
the input quantity from SI to the membership function's unit before evaluation,
so `85fahrenheit#hot` correctly evaluates against Celsius parameters.

Dynamic sets — extend `AbstractMembershipFunction` to inherit null/NaN handling
and [0,1] clamping:
```java
public class LearnedMembership extends AbstractMembershipFunction {
    private final double[] dataPoints;

    public LearnedMembership(String name, double[] dataPoints) {
        super(name);
        this.dataPoints = dataPoints;
    }

    @Override
    protected double computeDegree(double value) {
        // interpolate from dataPoints
    }
}
```

Dynamic implementations should always extend `AbstractMembershipFunction` rather
than directly implement `MembershipFunction`. Direct `MembershipFunction`
implementations bypass the null/NaN guards and [0,1] clamping provided by
`AbstractMembershipFunction.evaluate()`. For ML-derived functions that may return
values outside [0,1], skipping clamping produces incorrect FuzzyValues.

## FuzzySetProvider

```java
package org.mvel3.imperfect;

public interface FuzzySetProvider {
    MembershipFunction resolve(String setName);
}
```

Implementations can be:
- **StaticFuzzySetProvider** — backed by a `Map<String, MembershipFunction>` populated
  from Java classes (e.g., via static imports or manual registration)
- **DynamicFuzzySetProvider** — backed by runtime data, database, or ML model output
- **CompositeFuzzySetProvider** — chains multiple providers (static first, dynamic fallback)

The provider is supplied to the evaluator context, mirroring `ExchangeRateProvider`
for currency. See §Provider Discovery for the dual transpiler/interpreter paths.

## `#` Modifier — Type-Driven Dispatch

Refactor the transpiler's `HashTagExpr` handling from special-case if-branches into
a general typed dispatch mechanism.

### Dispatch Logic

The type of the left-hand expression determines `#` behaviour:

| Priority | Left-hand type | Tag condition | Behaviour |
|----------|---------------|---------------|-----------|
| 1 | `Quantity<Currency>` | tag is known static method returning `Quantity<Currency>` | Currency conversion via `CurrencyOps.convert()` |
| 2 | Any type | tag IS in `resolvedStaticMethods` | Static method call — unit function |
| 3 | `Quantity<D>` (non-Currency) | tag NOT in `resolvedStaticMethods`, FuzzySetProvider in scope | Fuzzy evaluation via `FuzzyOps.evaluate()` |
| 4 | Any type | (fallthrough) | Static method call (will compile-error if not imported) |

**Critical ordering:** Static method resolution (priority 2) takes precedence over
fuzzy dispatch (priority 3). This prevents `distance#km` from being routed to
`FuzzyOps.evaluate()` when a FuzzySetProvider is in scope — `km` is a known static
import and must remain a unit function call. Only tags that are NOT in
`resolvedStaticMethods` are eligible for fuzzy dispatch.

The fallthrough is a static method call, e.g. `10#kg` becomes `kg("10")`. This
is not a cast — it invokes a statically-imported unit function.

### FuzzyOps

```java
package org.mvel3.imperfect;

public class FuzzyOps {
    public static FuzzyValue evaluate(Quantity<?> input, FuzzySetProvider provider,
                                       String setName) {
        MembershipFunction fn = provider.resolve(setName);
        if (fn == null) {
            throw new IllegalArgumentException("Unknown fuzzy set: " + setName);
        }
        BigDecimal crispValue;
        if (fn.unit() != null) {
            if (input.unit() == null) {
                throw new IllegalArgumentException(
                    "Cannot convert null-unit Quantity to " + fn.unit()
                    + " for fuzzy set '" + setName + "'. "
                    + "Quantities used in fuzzy evaluation must have an explicit unit.");
            }
            @SuppressWarnings("unchecked")
            BigDecimal converted = input.in((UnitType) fn.unit());
            crispValue = converted;
        } else {
            crispValue = input.siValue();
        }
        double degree = fn.evaluate(crispValue);
        return new FuzzyValue(degree, setName);
    }
}
```

**Wildcard type constraint:** `Quantity.in()` is declared as `BigDecimal in(UnitType<D>)`,
where `D` is the record's type parameter. When `input` is `Quantity<?>`, D is
a captured wildcard and passing `UnitType<?>` requires a raw-type cast. The
`@SuppressWarnings("unchecked")` cast is safe at runtime **only when
`input.unit()` is non-null** — a precondition now explicitly enforced.

**Null-unit guard:** `Quantity.in()` only calls `unit.validateConvert(targetUnit)`
when `input.unit() != null`. A null-unit Quantity would skip dimension checking
entirely and divide the SI value by the target unit's SI factor regardless of
dimensional compatibility. The explicit null check in `FuzzyOps.evaluate()` catches
this case with a clear error message rather than silently returning a wrong crisp
value.

When no membership function unit is declared, `input.siValue()` is used — this
always works regardless of null unit.

### Transpiler Changes

`MVELToJavaRewriter` HashTagExpr handling — updated ordering:

1. If tag is in `context.getResolvedStaticMethods()`:
   - If left-hand type is `Quantity<Currency>` AND tag returns `Quantity<Currency>` → currency path
   - Else → static method call (unit function path)
2. If left-hand type is `Quantity<D>` for non-Currency D AND `getFuzzySetProviderVar()` is present →
   emit `FuzzyOps.evaluate(expr, providerVar, "setName")`
3. Fall through to static method call (will compile-error if tag not imported)

**Transpile-time fuzzy set resolution:** The transpiler checks whether a
`FuzzySetProvider` variable exists in the declaration scope (via
`TranspilerContext.getFuzzySetProviderVar()`). If a provider is available and the
tag is NOT a known static method import, the `#` tag is treated as a fuzzy set
name. Actual set name resolution happens at runtime through the provider.

### Interpreter Changes

Add `visitHashTagExpression` to `Mvel3InterpreterVisitor`. The `#` modifier
currently has NO interpreter support — it only works in transpiled mode. This
method must handle the full dispatch, not just fuzzy:

1. **Static method fallthrough:** Scan `evalContext.getImports()` for a static
   method named `tag`. For each import string, resolve the declaring class via
   `Class.forName()` or `EvalContext.resolveClass()`, then look for a public
   static method named `tag` taking the LHS result type. If found, invoke via
   `MethodInvoker.invokeStatic(cls, tag, result)` and return. This matches the
   transpiler's priority-2 path: a unit function call like `temperature#celsius`
   finds the class that imports the static `celsius()` method.
2. Evaluate the left-hand expression to get `result`
3. If `result` is a `Quantity<Currency>` (i.e., `result instanceof Quantity<?> q && q.unit() instanceof AbstractCurrencyUnit`) AND `ExchangeRateProvider` is configured → currency conversion via `CurrencyOps.convert()`
4. If `result` is a **non-Currency** `Quantity` (i.e., `result instanceof Quantity<?> q && !(q.unit() instanceof AbstractCurrencyUnit)`) AND `FuzzySetProvider` is configured → fuzzy evaluation via `FuzzyOps.evaluate()`
5. Throw: `"Cannot apply '#' modifier to tag '" + tag + "' on " + result.getClass()`

**Step ordering note:** Step 1 (static method lookup via imports) runs first,
before evaluating the LHS, to match the transpiler's priority-2 behavior. For
unit function tags like `celsius`, `km`, `usd`, this avoids incorrectly routing
them to currency or fuzzy paths. The import scan only succeeds for tags that
correspond to actual static imports — unknown tags fall through to step 2.

**Currency detection:** At runtime, `Quantity<Currency>` is identified by checking
`unit() instanceof AbstractCurrencyUnit` (all concrete currency units extend
`org.mvel3.units.currency.AbstractCurrencyUnit`). This matches the runtime type
without needing generic type information.

This is a larger scope than fuzzy alone — it brings the entire `#` modifier to
the interpreter for the first time.

## Operator Dispatch

### Binary: `&&` and `||` via OverloadRewriter

The existing `OverloadRewriter` handles `BinaryExpr` operators (arithmetic and
comparison) for BigDecimal, Quantity, Point, and UncertainQuantity. None of the
four existing overload implementations handle `AND` or `OR` operators. Adding
FuzzyValue `&&`/`||` handling extends the OverloadRewriter to logical operators
for the first time.

Register a `fuzzyValueOverload` function in `OverloadRewriter`:

| Expression | Rewritten to |
|-----------|-------------|
| `fuzzyA && fuzzyB` | `FuzzyValue.and(fuzzyA, fuzzyB)` |
| `fuzzyA \|\| fuzzyB` | `FuzzyValue.or(fuzzyA, fuzzyB)` |
| `fuzzyA > fuzzyB` | `fuzzyA.compareTo(fuzzyB) > 0` |
| `fuzzyA == fuzzyB` | `fuzzyA.compareTo(fuzzyB) == 0` |
| `fuzzyA > 0.5` | `fuzzyA.degree() > 0.5` |

For `fuzzyA > 0.5` (mixed FuzzyValue/double comparison), the rewrite accesses
`degree()` directly rather than introducing a non-standard `compareTo(double)`
overload.

**Short-circuit semantics:** Rewriting `&&`/`||` to static method calls means
both operands are always evaluated. Java's `&&` short-circuits when the left
operand is false. For fuzzy AND (`min`), short-circuiting when degree=0.0 is
theoretically valid but extremely rare — membership functions almost never return
exactly 0.0. In the typical usage (`temperature#hot && humidity#humid`), both
`#` evaluations are independent and already complete before `&&` applies. The
semantic change is documented here; the named operator alternative (`AND`/`OR`
via the infix SPI) is available where explicit non-short-circuit semantics are
preferred.

### Unary: `!` via MVELToJavaRewriter

The `OverloadRewriter` has no unary expression support. The `UnaryExpr` case in
`MVELToJavaRewriter.rewriteNode()` performs no `calculateResolvedType()` calls
today — it uses only AST instance checks (`instanceof BigDecimalLiteralExpr`,
`instanceof BigIntegerLiteralExpr`).

A new LOGICAL_COMPLEMENT case is added as the first check in the UnaryExpr
if-else chain:

```java
case "UnaryExpr":
    UnaryExpr unaryExpr = (UnaryExpr) node;
    if (unaryExpr.getOperator() == UnaryExpr.Operator.LOGICAL_COMPLEMENT) {
        rewriteNode(unaryExpr.getExpression());  // rewrite children first
        try {
            ResolvedType operandType = unaryExpr.getExpression().calculateResolvedType();
            if (operandType.describe().equals(FUZZY_VALUE_NAME)) {
                context.getUnit().addImport("org.mvel3.imperfect.FuzzyValue");
                MethodCallExpr notCall = new MethodCallExpr(
                    null, new NameExpr("FuzzyValue"), null,
                    new SimpleName("not"),
                    NodeList.nodeList(unaryExpr.getExpression().clone()));
                unaryExpr.replace(notCall);
                break;
            }
        } catch (Exception e) {
            // Type resolution failed — leave !expr for Java boolean handling
        }
        // Fall through: not FuzzyValue, leave !expr for Java boolean semantics
    } else if ((unaryExpr.getOperator() == UnaryExpr.Operator.MINUS || ...
```

Where `FUZZY_VALUE_NAME = "org.mvel3.imperfect.FuzzyValue"` (a constant mirroring
`QUANTITY_NAME` in `OverloadRewriter`).

**Mechanism:**
1. LOGICAL_COMPLEMENT is checked first, before the MINUS/PLUS/BITWISE_COMPLEMENT literal-folding cases
2. Children are rewritten before type resolution (same pattern as HashTagExpr)
3. `calculateResolvedType()` is wrapped in try-catch — same pattern as HashTagExpr line 243 which also uses try-catch on `calculateResolvedType()`
4. On type resolution failure: silent fallthrough leaves `!expr` as-is, which is correct Java boolean semantics and will compile-error if expr is not boolean

| Expression | Rewritten to |
|-----------|-------------|
| `!fuzzyA` | `FuzzyValue.not(fuzzyA)` |

### Named Operators via Infix SPI

The `~` prefix on operators (grammar: `Mvel3Parser.g4:136-138`) provides explicit
imperfect semantics for mixed contexts. Users can register `AND`/`OR`/`NOT` as
named infix operators via the pluggable operator SPI (`OperatorRegistry`) if they
prefer named alternatives over `&&`/`||`/`!`.

SETTLED: The imperfect operator prefix is `~` (tilde), as defined in the grammar.
`±` is the `PLUS_MINUS` token used exclusively for `UncertainQuantity` construction
(e.g. `a ± b`). It has no relation to imperfect reasoning dispatch.

## Provider Discovery — Dual Path

### Transpiler Path: TranspilerContext

Add `getFuzzySetProviderVar()` and `discoverFuzzySetProvider()` to `TranspilerContext`,
mirroring the existing `getExchangeRateProviderVar()` / `discoverExchangeRateProvider()`
pattern exactly:

```java
public class TranspilerContext<T, K, R> {
    private String fuzzySetProviderVar;
    private boolean fuzzySetProviderScanned;

    public java.util.Optional<String> getFuzzySetProviderVar() {
        if (!fuzzySetProviderScanned) {
            discoverFuzzySetProvider();
        }
        return java.util.Optional.ofNullable(fuzzySetProviderVar);
    }

    private void discoverFuzzySetProvider() {
        fuzzySetProviderScanned = true;
        if (evaluatorInfo == null || evaluatorInfo.variableDeclarations() == null) { return; }
        String found = null;
        for (Declaration<?> decl : evaluatorInfo.variableDeclarations()) {
            if (decl.type() != null && decl.type().getClazz() != null
                && org.mvel3.imperfect.FuzzySetProvider.class.isAssignableFrom(decl.type().getClazz())) {
                if (found != null) {
                    throw new RuntimeException("Ambiguous fuzzy set provider — found '"
                        + found + "' and '" + decl.name() + "', only one allowed");
                }
                found = decl.name();
            }
        }
        if (evaluatorInfo.contextDeclaration() != null
                && evaluatorInfo.contextDeclaration().type() != null) {
            Class<?> ctxClass = evaluatorInfo.contextDeclaration().type().getClazz();
            if (ctxClass != null) {
                for (java.lang.reflect.Method m : ctxClass.getMethods()) {
                    if (org.mvel3.imperfect.FuzzySetProvider.class.isAssignableFrom(m.getReturnType())) {
                        String getterName = m.getName();
                        if (found != null) {
                            throw new RuntimeException("Ambiguous fuzzy set provider — found '"
                                + found + "' and '" + getterName + "', only one allowed");
                        }
                        found = getterName + "()";
                    }
                }
            }
        }
        if (found != null) {
            fuzzySetProviderVar = found;
        }
    }
}
```

This is a line-for-line mirror of `discoverExchangeRateProvider()` with
`ExchangeRateProvider.class` replaced by `FuzzySetProvider.class`. Ambiguity
(multiple providers found) throws at transpile time. Context getters are
discovered in addition to direct variable declarations.

### Interpreter Path: EvalContext

`EvalContext` gains `FuzzySetProvider` and `ExchangeRateProvider` fields with
setter access and parent-child propagation:

```java
public class EvalContext {
    // ... existing fields ...
    private FuzzySetProvider fuzzySetProvider;
    private ExchangeRateProvider exchangeRateProvider;

    // --- Provider access ---

    public EvalContext withFuzzySetProvider(FuzzySetProvider provider) {
        this.fuzzySetProvider = provider;
        return this;
    }

    public EvalContext withExchangeRateProvider(ExchangeRateProvider provider) {
        this.exchangeRateProvider = provider;
        return this;
    }

    public FuzzySetProvider getFuzzySetProvider() {
        if (fuzzySetProvider != null) return fuzzySetProvider;
        return parent != null ? parent.getFuzzySetProvider() : null;
    }

    public ExchangeRateProvider getExchangeRateProvider() {
        if (exchangeRateProvider != null) return exchangeRateProvider;
        return parent != null ? parent.getExchangeRateProvider() : null;
    }
}
```

**Provider inheritance:** Providers propagate from parent to child contexts via the
`parent` field (same pattern as `resolvers` and `imports`). A child context's
`getFuzzySetProvider()` checks the child first, then the parent chain.

**Existing constructors:** All three existing constructors are unchanged. Providers
are injected via the `with*()` builder methods after construction:

```java
EvalContext ctx = new EvalContext(variables)
    .withFuzzySetProvider(new StaticFuzzySetProvider(sets))
    .withExchangeRateProvider(fixedRateProvider);
```

When no `FuzzySetProvider` is configured, `visitHashTagExpression` with a fuzzy
tag throws: "No FuzzySetProvider configured. Register one via
EvalContext.withFuzzySetProvider()."

This is a NEW pattern — `ExchangeRateProvider` did not previously exist in
`EvalContext` (the currency `#` path was transpiler-only).

## Drools Integration

Fuzzy membership evaluation works in Drools constraint expressions:

```drl
rule "Cooling needed"
when
    $t : Temperature(value#hot > 0.7)
then
    activate("cooling")
end
```

`value#hot` evaluates the membership function inline, producing a `FuzzyValue`.
The `> 0.7` comparison checks the degree against the threshold (rewritten to
`value#hot.degree() > 0.7` by the OverloadRewriter).

The `FuzzySetProvider` is supplied via the KieBase configuration, making fuzzy
set definitions available to all rules in the session.

## Forward Compatibility with #611

Issue #611 requires cross-formalism type safety: `var invalid = pFault AND hotness;
// compile error: Probability AND FuzzyDegree`. This is compatible with #610's
design:

1. **D6 (degrees are universal within fuzzy) is NOT contradicted by #611.** D6 says
   temperature-hot can AND with humidity-high — both are fuzzy degrees. #611 says
   Probability cannot AND with FuzzyDegree — these are different formalisms. These
   are orthogonal concerns.

2. **Cross-formalism type safety is enforced by distinct types.** When #611 adds
   `ProbabilityValue`, the OverloadRewriter dispatches based on the left operand's
   type. `fuzzyA && fuzzyB` calls `FuzzyValue.and()`, `probA && probB` calls
   `ProbabilityValue.and()`. `fuzzyA && probB` tries `FuzzyValue.and(FuzzyValue,
   FuzzyValue)` with a ProbabilityValue argument — a compile-time type error.

3. **FuzzyValue can implement a formalism marker interface later.** Records can
   implement interfaces. When #611 ships, `FuzzyValue implements ImperfectValue<Fuzzy>`
   is an additive, non-breaking change. No type parameter is needed on FuzzyValue
   now.

4. **Named operators provide explicit formalism dispatch.** The infix SPI already
   separates crisp and imperfect variants (`OperatorRegistry.get()` vs
   `getImperfect()`). #611's `AND`/`OR` operators are naturally registered as
   formalism-specific named operators.

## Testing Strategy

1. **FuzzyValue unit tests** — degree clamping, NaN rejection (the `!(>= &&
   <=)` check), and/or/not algebra, comparisons, null setName for computed values
2. **Membership function tests** — each shape (triangular, trapezoidal, gaussian,
   sigmoid) with known inputs and expected outputs, unit conversion
3. **AbstractMembershipFunction tests** — null/NaN handling, [0,1] clamping
4. **Provider tests** — static, dynamic, composite resolution
5. **FuzzyOps integration tests** — `#` evaluation on quantities, unit conversion;
   null-unit Quantity with unit-declaring membership function throws clear error
6. **Interpreter tests** — `visitHashTagExpression` with full dispatch (static
   method via imports, currency, fuzzy, error fallthrough);
   `EvalContext.withFuzzySetProvider()` injection; Currency Quantity not routed
   to fuzzy path
7. **Transpiler tests** — compiled-mode fuzzy evaluation, provider discovery,
   static-method-takes-precedence-over-fuzzy (e.g. `distance#km` with provider in scope)
8. **OverloadRewriter tests** — `&&`, `||`, comparison operators on FuzzyValue
9. **UnaryExpr tests** — `!` on FuzzyValue; type resolution failure fallthrough
10. **Cross-domain tests** — combining fuzzy values from different dimensions
11. **Dispatch ordering tests** — `Quantity#unitMethod` beats `Quantity#fuzzySet`

## Decisions

| ID | Decision | Rationale |
|----|----------|-----------|
| D1 | Record, not class | Immutable value semantics; can implement interfaces for #611 |
| D2 | `org.mvel3.imperfect` package | Shared package for all imperfect reasoning formalisms |
| D3 | `&&`/`\|\|` lose short-circuit | Documented; both operands are typically already-evaluated FuzzyValues |
| D4 | Named `AND`/`OR` available via infix SPI | Alternative for explicit non-short-circuit semantics |
| D5 | Static method takes priority over fuzzy dispatch | `distance#km` must stay a unit call even with FuzzySetProvider in scope |
| D6 | Degrees universal within fuzzy formalism | Cross-set operations (hot AND humid) are valid; cross-formalism (#611) is not |
| D7 | `~` is the imperfect operator prefix | Grammar uses tilde; `±` is for UncertainQuantity only |
| D8 | Null setName for computed values | Avoids unbounded string growth; computed values with same degree are equal |
| D9 | MembershipFunction has optional unit() | Enables natural-unit parameterisation; SI fallback when unset |
| D10 | Unchecked cast in FuzzyOps.evaluate, guarded by null check | Cast safe only when input.unit() non-null; null-unit guard throws before cast |
| D11 | EvalContext.with*() builder methods | Consistent with existing mutable field (indexTarget); no constructor churn |
| D12 | NaN rejected via `!(>= && <=)` negated form | Direct comparison `< 0.0 \|\| > 1.0` admits NaN silently per IEEE 754 |

## Out of Scope

- Other imperfect reasoning formalisms (probability, certainty factors, belief) → #611
- Defuzzification (converting fuzzy output back to crisp values) → future issue
- Fuzzy rule aggregation strategies (how multiple fuzzy rules combine) → future issue

## References

- #610 — issue description
- #611 — imperfect reasoning operators (depends on #610)
- #608 — currency with exchange rates (established the provider pattern)
- #602 — derived dimension algebra
- #577 — unit-aware quantities foundation
- `ExchangeRateProvider.java` — provider pattern precedent
- `CurrencyOps.java` — `#` modifier dispatch precedent
- `OverloadRewriter.java` — operator dispatch mechanism (extends to logical operators)
- `MVELToJavaRewriter.java` — HashTagExpr handling, UnaryExpr extension point
- `TranspilerContext.java` — provider discovery (new `getFuzzySetProviderVar()`)
- `Mvel3InterpreterVisitor.java` — interpreter visitor (new `visitHashTagExpression`);
  `dispatchStatic()` for static method invocation pattern
- `Mvel3Parser.g4:136-138` — `~` prefix for imperfect operators
- `OperatorRegistry.java` — crisp/imperfect operator separation
- `AbstractCurrencyUnit.java` — runtime currency detection in interpreter
