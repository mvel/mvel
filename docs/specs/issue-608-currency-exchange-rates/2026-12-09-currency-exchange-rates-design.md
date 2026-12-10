# Currency with Exchange Rates — Design Spec

**Issue:** mvel/mvel#608
**Date:** 2026-12-09

## Summary

Add currency support to MVEL3's unit framework. Currency participates in the
Dimension system (enabling dimension algebra like `100usd / 5hr` → CurrencyPerTime)
but its conversion mechanism differs from physical units: currency exchange is a
market operation requiring an external provider, not a constant-factor identity
transform.

Cross-currency addition is a compile error. Explicit conversion uses the existing
`#` operator: `50eur#usd`. The exchange rate provider is discovered automatically
from context variables via marker interface. Rate modifiers (`#ph`, `#pd`, `#ps`)
provide readable shorthand for per-time rates.

### Relationship to prior work

This design builds on:
- **#577** — Unit-aware quantities: Dimension, UnitType, Quantity, `#` operator, bare suffix syntax
- **#602** — Derived dimension algebra: DimensionVector arithmetic
- **#603** — Points vs quantities: Point/Quantity split, `#delta` modifier
- **#505** — Pluggable infix operators: OverloadRewriter dispatch

No grammar changes needed. No new AST nodes. Currency is an application of the
existing framework with transpiler-level specialisation for exchange semantics.

## Design Principle: Conversion vs Exchange

Physical unit conversion is an identity transform — 1 ft IS 0.3048 m. The
quantities are the same thing expressed differently. `siFactor()` captures
this relationship completely.

Currency conversion is an exchange — 1 EUR costs 1.08 USD today. It's a market
price, not a mathematical identity. There is no SI base currency. Rates are
time-varying, context-dependent, and not unique (bid/ask spread).

The framework distinguishes these two operations even though both use the `#`
operator. The transpiler knows the dimension of both operands and generates
different code:
- Physical: constant-factor multiplication via `siFactor()`
- Currency: provider call via `CurrencyOps.convert()`

## Core Model

### Currency Dimension and UnitTypes

```java
public interface Currency extends Dimension {}

public class USD implements UnitType<Currency> {
    public static final USD INSTANCE = new USD();
    @Override
    public BigDecimal siFactor() { return BigDecimal.ONE; }
    @Override
    public DimensionVector dimensionVector() { return DimensionVector.of(Currency.class); }
}
```

All currency UnitTypes return `siFactor() = 1.0`. No SI normalisation.
Currency quantities store raw values in their original currency.

**Singleton UnitTypes.** Currency UnitTypes are singletons (public static
final INSTANCE). This is required because currency operations use unit
equality checks (`unit.equals(other.unit())`) to distinguish same-currency
from cross-currency. Java's default `Object.equals()` uses reference
identity — two `new USD()` instances would not be equal. Alias methods
use the singleton: `public static Quantity<Currency> usd(String v) { return Quantity.of(v, USD.INSTANCE); }`.

This is a broader design choice: a "unit" IS a singleton concept (there is
only one USD). Physical UnitTypes should also be singletons for consistency,
though it has never mattered because physical unit arithmetic uses `siValue`
exclusively and never checks unit equality. Currency is the first dimension
that requires it.

**DimensionRegistry.** Currency must be registered as a base dimension:

```java
registerBase(building, Currency.class);
```

This enables DimensionVector resolution for derived dimensions involving
currency (e.g., CurrencyPerTime). Currency-derived dimensions
(CurrencyPerTime, CurrencyPerMass) are expressed as DimensionVectors —
no `@DimensionDef`-annotated classes needed unless a host application
wants named types.

### ExchangeRateProvider

```java
public interface ExchangeRateProvider {
    BigDecimal rate(UnitType<Currency> from, UnitType<Currency> to);
}
```

Pair-based interface. Provider handles internal mechanics (base-relative
rates, triangulation, direct pair lookups) — the interface doesn't constrain
the implementation.

### AbstractBaseRelativeProvider

The recommended extension point for implementors:

```java
public abstract class AbstractBaseRelativeProvider implements ExchangeRateProvider {
    protected abstract BigDecimal rateToBase(UnitType<Currency> currency);

    @Override
    public BigDecimal rate(UnitType<Currency> from, UnitType<Currency> to) {
        if (from == to) return BigDecimal.ONE;
        BigDecimal fromRate = rateToBase(from);
        BigDecimal toRate = rateToBase(to);
        return fromRate.divide(toRate, MathContext.DECIMAL128);
    }
}
```

Mirrors how most rate sources work — ECB publishes relative to EUR, Fed
publishes relative to USD. Implementors supply `rateToBase()` and get
pair-based `rate()` for free via triangulation.

### CurrencyOps Utility

```java
public class CurrencyOps {
    public static Quantity<Currency> convert(
            Quantity<Currency> amount,
            UnitType<Currency> targetUnit,
            ExchangeRateProvider provider) {
        BigDecimal rate = provider.rate(amount.unit(), targetUnit);
        BigDecimal converted = amount.siValue().multiply(rate);
        return new Quantity<>(converted, targetUnit, amount.dims());
    }
}
```

This is what the transpiler generates calls to. Java API callers can also
use it directly.

## Syntax

All three existing forms work for currency quantities — no new syntax:

```mvel
import static org.mvel3.units.currency.CurrencyUnits.*;

100usd          // bare suffix
100#usd         // numeric hash tag
"100"#usd       // string hash tag
```

### Currency Exchange via `#`

The `#` operator converts between currencies:

```mvel
50eur#usd       // 50 EUR converted to USD equivalent
```

The transpiler detects that the left side is `Quantity<Currency>` and the
right side is a different currency alias. Instead of generating a
constant-factor conversion, it generates:

```java
CurrencyOps.convert(eur("50"), USD, fx)
```

Where `fx` is the `ExchangeRateProvider` discovered from context.

### Cross-Currency Addition

Cross-currency addition is a compile error:

```mvel
100usd + 50eur          // COMPILE ERROR: convert explicitly with #
100usd + 50eur#usd      // OK: EUR converted to USD first, then added
100usd + 50usd          // OK: same currency, plain arithmetic
```

Same-currency addition works without a provider — no conversion needed.

### Rate Modifiers

General-purpose `#` modifiers for "per unit" rates:

```mvel
import static org.mvel3.units.rates.RateModifiers.*;

50usd#ph        // 50 USD per hour → Quantity with CurrencyPerTime dimension
120usd#pd       // 120 USD per day
9.81m#ps#ps     // 9.81 m/s² (chained: per second, per second)
```

Each modifier is an imported static method that divides by one unit:

```java
public class RateModifiers {
    public static <D extends Dimension> Quantity<?> ph(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", new Hours()));
    }
    public static <D extends Dimension> Quantity<?> pd(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", new Days()));
    }
    public static <D extends Dimension> Quantity<?> ps(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", new Seconds()));
    }
    public static <D extends Dimension> Quantity<?> pm(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", new Minutes()));
    }
}
```

Works with any dimension, not just currency. `50kg#ph` → mass per hour.

### Dimension Algebra

Currency participates in the dimension system via DimensionVector:

```mvel
var rate = 75usd#ph;              // CurrencyPerTime
var cost = rate * 160hr;          // CurrencyPerTime × Time → Currency
var unitPrice = 500usd / 10kg;   // Currency / Mass → CurrencyPerMass
```

The DimensionVector algebra from #602 handles derived dimensions.

**Unit preservation through algebra.** When dimension algebra collapses
back to a base dimension that one operand belongs to, the concrete unit
is preserved. `75usd#ph * 160hr` → CurrencyPerTime × Time → the result
has dimension Currency AND retains the USD unit from the left operand.

Without this, the result of `rate * time` would have `unit = null` (as
`multiplyBy`/`divideBy` currently set unit to null). For physical units
this is recoverable via `.in(metres)`. For currency, `.in()` throws
(by design), so the unit must be carried forward.

The rule: when `multiplyBy`/`divideBy` produces a result whose
DimensionVector matches a single base dimension, and one operand's unit
belongs to that dimension, the result inherits that operand's unit.

## Provider Discovery

The transpiler scans declared variable types for `ExchangeRateProvider`
implementations. No special builder API needed:

```java
// MAP context
MVEL.map()
    .variable("fx", MyRateProvider.class)
    .variable("price", BigDecimal.class)
    .expression("price#usd + 50eur#usd")
    .compile();

// POJO context — provider is a getter on the context object
MVEL.pojo(OrderContext.class)  // has getRateProvider() : ExchangeRateProvider
    .expression("lineTotal + shipping#usd")
    .compile();
```

### Compile-Time Rules

| Situation | Result |
|-----------|--------|
| Zero providers + cross-currency `#` | Error: "Cross-currency conversion requires an ExchangeRateProvider in scope" |
| Two+ providers | Error: "Ambiguous exchange rate provider — found 'fx' and 'rates', only one allowed" |
| One provider + cross-currency `#` | Generates `CurrencyOps.convert(..., providerVar)` |
| Same-currency everything | No provider needed, no error |

### Compile-Time Unknown Currencies

When operand types are `Quantity<Currency>` without concrete unit proof
(e.g., returned from a method), the transpiler generates a plain
`x.add(y)` call. The runtime validation hook (`validateAdd`) on the
currency UnitType handles the check — if units differ, it throws
`CurrencyMismatchException`.

The compile error for cross-currency `+` only fires when the transpiler
can prove the units differ. When it cannot prove they're the same, it
delegates to the runtime guard.

## Runtime Guards

For Java API callers who bypass the transpiler, runtime guards prevent
silently incorrect results. These are implemented via validation hooks
on `UnitType`, not via currency-specific branching in `Quantity`.

### Validation Hooks on UnitType

```java
public interface UnitType<D extends Dimension> {
    BigDecimal siFactor();
    default BigDecimal siOffset() { return BigDecimal.ZERO; }
    DimensionVector dimensionVector();

    default void validateAdd(UnitType<D> other) {}
    default void validateConvert(UnitType<D> target) {}
}
```

Currency UnitTypes override both:

```java
public class USD implements UnitType<Currency> {
    // ...
    @Override
    public void validateAdd(UnitType<Currency> other) {
        if (this != other) {
            throw new CurrencyMismatchException(this, other);
        }
    }
    @Override
    public void validateConvert(UnitType<Currency> target) {
        throw new UnsupportedOperationException(
            "Currency conversion requires ExchangeRateProvider — use CurrencyOps.convert()");
    }
}
```

`Quantity.add()` calls `unit.validateAdd(other.unit())` generically.
`Quantity.in()` calls `unit.validateConvert(targetUnit)` generically.
No Currency import in Quantity, no dimension-specific branching.
Domain-specific behaviour lives in the domain-specific type.

This also future-proofs the design for other dimensions that might need
similar validation.

### CurrencyMismatchException

Extends `DimensionMismatchException` (which extends `IllegalArgumentException`).
Carries the two `UnitType<Currency>` values for programmatic access.
Message directs callers to `CurrencyOps.convert()`.

These guards do not affect transpiled code — the transpiler never generates
calls to `Quantity.add()` for cross-currency or `Quantity.in()` for currency.
They are safety nets for direct Java API usage.

## Transpiler Integration

### OverloadRewriter Changes

The existing `quantityOverload` in `OverloadRewriter` dispatches on
`Quantity` type. For currency, it must additionally:

1. Inspect the generic type argument to check if `D` is `Currency`
2. For `+`/`-`: determine if both operands have the same concrete UnitType
3. If same currency → generate `left.add(right)` (existing path)
4. If different currency → generate compile error
5. If unknown at compile time → generate runtime unit-equality check

### Hash-Tag Rewriter Changes

The `#` rewriter currently handles:
- Bare suffix: `5#s` → `s("5")`
- Hash-tag chaining: `20celsius#delta` → `delta(celsius("20"))`

New case for currency exchange:
- Left side resolves to `Quantity<Currency>` with unit X
- Right side resolves to a currency alias for unit Y (where X ≠ Y)
- Generate `CurrencyOps.convert(leftExpr, Y, providerVar)`

Same-currency `#` (e.g., `50usd#usd`) is a no-op — optimised away at
compile time, no provider needed.

### Hash-Tag Disambiguation

The `#` tag resolves to an imported static method. The rewriter must
distinguish currency exchange from other transformations. Precedence:

1. Does the tag resolve to a method returning `UnitType<Currency>` (via
   `@AliasFor` on a currency UnitType)? If the left side is also
   `Quantity<Currency>` with a different unit → **currency exchange**
2. Otherwise → **standard method call** (rate modifier, space modifier,
   physical unit conversion, type cast)

Currency aliases must not collide with rate modifier names. The built-in
set avoids this (`usd`, `eur`, etc. vs `ph`, `pd`, `ps`). If a host
application defines a currency alias that collides with a rate modifier,
the currency exchange interpretation wins (rule 1 takes priority).

### Provider Resolution in TranspilerContext

`VariableAnalyser` already tracks declared variables and their types. Add
a pass that identifies which variables implement `ExchangeRateProvider`.
Store the provider variable name in `TranspilerContext` for use by the
OverloadRewriter and hash-tag rewriter.

## Built-In Currencies

Ship `CurrencyUnits` with these common ISO 4217 currencies:

| Code | Currency | Alias |
|------|----------|-------|
| USD | US Dollar | `usd` |
| EUR | Euro | `eur` |
| GBP | British Pound | `gbp` |
| JPY | Japanese Yen | `jpy` |
| CHF | Swiss Franc | `chf` |
| CAD | Canadian Dollar | `cad` |
| AUD | Australian Dollar | `aud` |
| CNY | Chinese Yuan | `cny` |
| KRW | South Korean Won | `krw` |
| INR | Indian Rupee | `inr` |
| BRL | Brazilian Real | `brl` |
| MXN | Mexican Peso | `mxn` |
| SGD | Singapore Dollar | `sgd` |
| HKD | Hong Kong Dollar | `hkd` |
| SEK | Swedish Krona | `sek` |
| NOK | Norwegian Krone | `nok` |
| NZD | New Zealand Dollar | `nzd` |

Host applications extend by defining their own container classes with
additional UnitType implementations and static alias methods.

## Non-Goals

- **Currency-specific rounding** (JPY: 0 decimals, USD: 2 decimals) — deferred
  to host application. The framework uses `MathContext.DECIMAL128` for
  internal precision. Display/extraction rounding is a presentation concern.
- **Temporal consistency of rates** — if a provider returns different rates
  during a single evaluation, that's the provider's concern. Framework does
  not snapshot rates.
- **Compound currency literals** (`3usd50c`) — not supported. Use arithmetic:
  `3usd + 50c` (if `c` = cents alias defined).

## References

- [Issue #608](https://github.com/mvel/mvel/issues/608) — currency with exchange-rate awareness
- [Issue #577 spec](../issue-577-unit-aware-quantities/2026-12-08-unit-aware-quantities-design.md) — unit-aware quantities design
- [Issue #603 decisions](../issue-603-points-vs-quantities-type-system/decisions.md) — points vs quantities decisions
- [JSR-354](https://javamoney.github.io/apidocs/javax/money/MonetaryAmount.html) — Java Money and Currency API
- [Fowler's Money Pattern](https://martinfowler.com/eaaCatalog/money.html) — Patterns of Enterprise Application Architecture
- [Kent Beck's Money Bag](https://deque.blog/2017/08/17/a-study-of-4-money-class-designs-featuring-martin-fowler-kent-beck-and-ward-cunningham-implementations/) — deferred cross-currency evaluation
- `org.mvel3.units.UnitType` — siFactor contract
- `org.mvel3.units.Quantity` — core quantity record
- `org.mvel3.transpiler.MVELToJavaRewriter` — rewriter pipeline
- `org.mvel3.transpiler.OverloadRewriter` — operator dispatch
