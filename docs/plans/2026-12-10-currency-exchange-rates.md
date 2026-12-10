# Currency with Exchange Rates Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** [docs/specs/issue-608-currency-exchange-rates/2026-12-09-currency-exchange-rates-design.md](../specs/issue-608-currency-exchange-rates/2026-12-09-currency-exchange-rates-design.md)
**Focal issue:** #608 — unit-aware quantities: currency with exchange-rate awareness
**Issue group:** #608

**Goal:** Add currency support to MVEL3's unit framework with exchange rate providers, compile-time cross-currency error detection, and rate modifiers.

**Architecture:** Currency is a Dimension with `siFactor()=1.0`. Cross-currency addition is a compile error — explicit `#` conversion required. The transpiler detects currency operations and generates `CurrencyOps.convert()` calls using a provider discovered via marker interface. Validation hooks on `UnitType` provide runtime guards for Java API callers.

**Tech Stack:** Java 17, JUnit 5, AssertJ, JavaParser (mvel3 fork), ANTLR4

## Global Constraints

- All currency UnitTypes are singletons (`public static final INSTANCE`)
- `siFactor()` = `BigDecimal.ONE` for all currency UnitTypes
- No new ANTLR grammar rules or AST nodes
- Currency aliases follow the same `import static` pattern as temporal units
- Tests use `TranspilerTest` interface for transpilation verification

---

## Batch 1: Foundation — Currency types, provider, and runtime guards

After this batch: Currency dimension exists, exchange rate provider interface works, `CurrencyOps.convert()` works, validation hooks protect Java API callers. No transpiler changes yet — all tested via Java API.

### Task 1: Currency dimension, UnitTypes, and CurrencyUnits container

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/Currency.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/USD.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/EUR.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/GBP.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/JPY.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/CHF.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/CAD.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/AUD.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/CNY.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/KRW.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/INR.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/BRL.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/MXN.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/SGD.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/HKD.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/SEK.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/NOK.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/NZD.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyUnits.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/DimensionRegistry.java:14-16`
- Test: `mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyUnitsTest.java`

**Interfaces:**
- Produces: `Currency` interface (extends `Dimension`), `USD.INSTANCE`, `EUR.INSTANCE`, etc. (singleton `UnitType<Currency>` instances), `CurrencyUnits.usd(String)`, `CurrencyUnits.eur(String)`, etc. (alias methods returning `Quantity<Currency>`)

- [ ] **Step 1: Write failing test for currency quantity creation**

```java
package org.mvel3.units.currency;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mvel3.units.currency.CurrencyUnits.*;

class CurrencyUnitsTest {
    @Test
    void createUsdQuantity() {
        var price = usd("100");
        assertThat(price.siValue()).isEqualByComparingTo(new BigDecimal("100"));
        assertThat(price.unit()).isSameAs(USD.INSTANCE);
        assertThat(price.dims()).isEqualTo(DimensionVector.of(Currency.class));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=CurrencyUnitsTest#createUsdQuantity -pl mvel3-core`
Expected: FAIL — class Currency does not exist

- [ ] **Step 3: Implement Currency interface**

Use `ide_create_file` to create `mvel3-core/src/main/java/org/mvel3/units/currency/Currency.java`:

```java
package org.mvel3.units.currency;

import org.mvel3.units.Dimension;

public interface Currency extends Dimension {}
```

- [ ] **Step 4: Implement USD singleton UnitType**

Use `ide_create_file` for `mvel3-core/src/main/java/org/mvel3/units/currency/USD.java`:

```java
package org.mvel3.units.currency;

import org.mvel3.units.DimensionVector;
import org.mvel3.units.UnitType;
import java.math.BigDecimal;

public class USD implements UnitType<Currency> {
    public static final USD INSTANCE = new USD();
    @Override
    public BigDecimal siFactor() { return BigDecimal.ONE; }
    @Override
    public DimensionVector dimensionVector() { return DimensionVector.of(Currency.class); }
}
```

- [ ] **Step 5: Implement remaining currency UnitTypes**

Create EUR, GBP, JPY, CHF, CAD, AUD, CNY, KRW, INR, BRL, MXN, SGD, HKD, SEK, NOK, NZD — all following the same singleton pattern as USD. Each in its own file under `org.mvel3.units.currency`.

- [ ] **Step 6: Implement CurrencyUnits container**

Use `ide_create_file` for `mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyUnits.java`:

```java
package org.mvel3.units.currency;

import org.mvel3.units.Quantity;

public class CurrencyUnits {
    public static Quantity<Currency> usd(String v) { return Quantity.of(v, USD.INSTANCE); }
    public static Quantity<Currency> eur(String v) { return Quantity.of(v, EUR.INSTANCE); }
    public static Quantity<Currency> gbp(String v) { return Quantity.of(v, GBP.INSTANCE); }
    public static Quantity<Currency> jpy(String v) { return Quantity.of(v, JPY.INSTANCE); }
    public static Quantity<Currency> chf(String v) { return Quantity.of(v, CHF.INSTANCE); }
    public static Quantity<Currency> cad(String v) { return Quantity.of(v, CAD.INSTANCE); }
    public static Quantity<Currency> aud(String v) { return Quantity.of(v, AUD.INSTANCE); }
    public static Quantity<Currency> cny(String v) { return Quantity.of(v, CNY.INSTANCE); }
    public static Quantity<Currency> krw(String v) { return Quantity.of(v, KRW.INSTANCE); }
    public static Quantity<Currency> inr(String v) { return Quantity.of(v, INR.INSTANCE); }
    public static Quantity<Currency> brl(String v) { return Quantity.of(v, BRL.INSTANCE); }
    public static Quantity<Currency> mxn(String v) { return Quantity.of(v, MXN.INSTANCE); }
    public static Quantity<Currency> sgd(String v) { return Quantity.of(v, SGD.INSTANCE); }
    public static Quantity<Currency> hkd(String v) { return Quantity.of(v, HKD.INSTANCE); }
    public static Quantity<Currency> sek(String v) { return Quantity.of(v, SEK.INSTANCE); }
    public static Quantity<Currency> nok(String v) { return Quantity.of(v, NOK.INSTANCE); }
    public static Quantity<Currency> nzd(String v) { return Quantity.of(v, NZD.INSTANCE); }
}
```

- [ ] **Step 7: Register Currency in DimensionRegistry**

Use `ide_edit_member` on `DimensionRegistry` constructor to add `registerBase(building, Currency.class);` after the existing `registerBase` calls. Add the import for `org.mvel3.units.currency.Currency`.

- [ ] **Step 8: Run test to verify it passes**

Run: `mvn test -Dtest=CurrencyUnitsTest#createUsdQuantity -pl mvel3-core`
Expected: PASS

- [ ] **Step 9: Add tests for singleton identity and same-currency addition**

Add to `CurrencyUnitsTest`:

```java
@Test
void singletonIdentity() {
    var a = usd("100");
    var b = usd("50");
    assertThat(a.unit()).isSameAs(b.unit());
}

@Test
void sameCurrencyAddition() {
    var total = usd("100").add(usd("50"));
    assertThat(total.siValue()).isEqualByComparingTo(new BigDecimal("150"));
    assertThat(total.unit()).isSameAs(USD.INSTANCE);
}

@Test
void dimensionVectorMatchesAcrossCurrencies() {
    assertThat(usd("1").dims()).isEqualTo(eur("1").dims());
}
```

- [ ] **Step 10: Run tests**

Run: `mvn test -Dtest=CurrencyUnitsTest -pl mvel3-core`
Expected: PASS

- [ ] **Step 11: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/currency/ mvel3-core/src/test/java/org/mvel3/units/currency/ mvel3-core/src/main/java/org/mvel3/units/DimensionRegistry.java
git commit -m "feat: add Currency dimension, 17 UnitTypes, CurrencyUnits container, register in DimensionRegistry Refs #608"
```

### Task 2: ExchangeRateProvider, AbstractBaseRelativeProvider, and CurrencyOps

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/ExchangeRateProvider.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/AbstractBaseRelativeProvider.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyOps.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyMismatchException.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyOpsTest.java`

**Interfaces:**
- Consumes: `Currency`, `USD.INSTANCE`, `EUR.INSTANCE`, `Quantity<Currency>`, `CurrencyUnits.*`
- Produces: `ExchangeRateProvider.rate(UnitType<Currency>, UnitType<Currency>) → BigDecimal`, `AbstractBaseRelativeProvider` (abstract class), `CurrencyOps.convert(Quantity<Currency>, UnitType<Currency>, ExchangeRateProvider) → Quantity<Currency>`, `CurrencyMismatchException`

- [ ] **Step 1: Write failing test for CurrencyOps.convert**

```java
package org.mvel3.units.currency;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mvel3.units.currency.CurrencyUnits.*;

class CurrencyOpsTest {
    private final ExchangeRateProvider fixedProvider = (from, to) -> {
        if (from == USD.INSTANCE && to == EUR.INSTANCE) return new BigDecimal("0.92");
        if (from == EUR.INSTANCE && to == USD.INSTANCE) return new BigDecimal("1.08");
        if (from == to) return BigDecimal.ONE;
        throw new IllegalArgumentException("No rate for " + from + " → " + to);
    };

    @Test
    void convertEurToUsd() {
        var euros = eur("50");
        var result = CurrencyOps.convert(euros, USD.INSTANCE, fixedProvider);
        assertThat(result.siValue()).isEqualByComparingTo(new BigDecimal("54.00"));
        assertThat(result.unit()).isSameAs(USD.INSTANCE);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=CurrencyOpsTest#convertEurToUsd -pl mvel3-core`
Expected: FAIL — ExchangeRateProvider does not exist

- [ ] **Step 3: Implement ExchangeRateProvider interface**

Use `ide_create_file` for `mvel3-core/src/main/java/org/mvel3/units/currency/ExchangeRateProvider.java`:

```java
package org.mvel3.units.currency;

import org.mvel3.units.UnitType;
import java.math.BigDecimal;

public interface ExchangeRateProvider {
    BigDecimal rate(UnitType<Currency> from, UnitType<Currency> to);
}
```

- [ ] **Step 4: Implement CurrencyMismatchException**

Use `ide_create_file` for `mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyMismatchException.java`:

```java
package org.mvel3.units.currency;

import org.mvel3.units.DimensionMismatchException;
import org.mvel3.units.DimensionVector;
import org.mvel3.units.UnitType;

public class CurrencyMismatchException extends DimensionMismatchException {
    private final UnitType<Currency> from;
    private final UnitType<Currency> to;

    public CurrencyMismatchException(UnitType<Currency> from, UnitType<Currency> to) {
        super(from.dimensionVector(), to.dimensionVector(),
              "Currency mismatch: " + from.getClass().getSimpleName()
              + " and " + to.getClass().getSimpleName()
              + " — use CurrencyOps.convert() for cross-currency operations");
        this.from = from;
        this.to = to;
    }

    public UnitType<Currency> getFrom() { return from; }
    public UnitType<Currency> getTo() { return to; }
}
```

Note: `DimensionMismatchException` takes two `DimensionVector` args. Currency units share the same vector, so both args will be equal — the message carries the actual mismatch info. Check the existing constructor signature and adapt if needed.

- [ ] **Step 5: Implement CurrencyOps**

Use `ide_create_file` for `mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyOps.java`:

```java
package org.mvel3.units.currency;

import org.mvel3.units.Quantity;
import org.mvel3.units.UnitType;
import java.math.BigDecimal;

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

- [ ] **Step 6: Run test to verify it passes**

Run: `mvn test -Dtest=CurrencyOpsTest#convertEurToUsd -pl mvel3-core`
Expected: PASS

- [ ] **Step 7: Implement AbstractBaseRelativeProvider and test**

Use `ide_create_file` for `mvel3-core/src/main/java/org/mvel3/units/currency/AbstractBaseRelativeProvider.java`:

```java
package org.mvel3.units.currency;

import org.mvel3.units.UnitType;
import java.math.BigDecimal;
import java.math.MathContext;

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

Add test to `CurrencyOpsTest`:

```java
@Test
void abstractBaseRelativeProvider() {
    ExchangeRateProvider usdBased = new AbstractBaseRelativeProvider() {
        @Override
        protected BigDecimal rateToBase(UnitType<Currency> currency) {
            if (currency == USD.INSTANCE) return BigDecimal.ONE;
            if (currency == EUR.INSTANCE) return new BigDecimal("0.92");
            if (currency == GBP.INSTANCE) return new BigDecimal("0.79");
            throw new IllegalArgumentException("Unknown currency");
        }
    };
    var result = CurrencyOps.convert(gbp("100"), EUR.INSTANCE, usdBased);
    // GBP rate = 0.79, EUR rate = 0.92, so GBP→EUR = 0.79/0.92
    assertThat(result.unit()).isSameAs(EUR.INSTANCE);
}

@Test
void sameCurrencyRateIsOne() {
    ExchangeRateProvider provider = new AbstractBaseRelativeProvider() {
        @Override
        protected BigDecimal rateToBase(UnitType<Currency> currency) {
            return BigDecimal.ONE;
        }
    };
    assertThat(provider.rate(USD.INSTANCE, USD.INSTANCE)).isEqualByComparingTo(BigDecimal.ONE);
}
```

- [ ] **Step 8: Run all tests**

Run: `mvn test -Dtest=CurrencyOpsTest -pl mvel3-core`
Expected: PASS

- [ ] **Step 9: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/currency/ExchangeRateProvider.java mvel3-core/src/main/java/org/mvel3/units/currency/AbstractBaseRelativeProvider.java mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyOps.java mvel3-core/src/main/java/org/mvel3/units/currency/CurrencyMismatchException.java mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyOpsTest.java
git commit -m "feat: add ExchangeRateProvider, AbstractBaseRelativeProvider, CurrencyOps, CurrencyMismatchException Refs #608"
```

### Task 3: Validation hooks on UnitType and Quantity runtime guards

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/units/UnitType.java:5-10`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/Quantity.java:24-29,58`
- Modify: `mvel3-core/src/main/java/org/mvel3/units/currency/USD.java` (and all other currency UnitTypes)
- Test: `mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyUnitsTest.java`

**Interfaces:**
- Consumes: `UnitType<D>`, `Quantity<D>`, `CurrencyMismatchException`
- Produces: `UnitType.validateAdd(UnitType<D>)`, `UnitType.validateConvert(UnitType<D>)` (default no-op methods), currency UnitTypes override both

- [ ] **Step 1: Write failing test for cross-currency add rejection**

Add to `CurrencyUnitsTest`:

```java
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Test
void crossCurrencyAddThrows() {
    assertThatThrownBy(() -> usd("100").add(eur("50")))
        .isInstanceOf(CurrencyMismatchException.class);
}

@Test
void currencyInThrows() {
    assertThatThrownBy(() -> usd("100").in(EUR.INSTANCE))
        .isInstanceOf(UnsupportedOperationException.class);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=CurrencyUnitsTest#crossCurrencyAddThrows -pl mvel3-core`
Expected: FAIL — no exception thrown (currently adds raw values silently)

- [ ] **Step 3: Add validation hooks to UnitType interface**

Use `ide_edit_member` on `UnitType` interface to add two default methods after `dimensionVector()`:

```java
default void validateAdd(UnitType<D> other) {}
default void validateConvert(UnitType<D> target) {}
```

- [ ] **Step 4: Wire validation hooks into Quantity.add() and Quantity.in()**

Use `ide_replace_member` on `Quantity.add()` to add `unit.validateAdd(other.unit());` as the first line before the dimension check.

Use `ide_replace_member` on `Quantity.in()` to add `unit.validateConvert(targetUnit);` as the first line.

Updated `add()`:
```java
if (unit != null && other.unit() != null) {
    unit.validateAdd(other.unit());
}
if (!dims.equals(other.dims)) {
    throw new DimensionMismatchException(dims, other.dims);
}
return new Quantity<>(siValue.add(other.siValue), unit, dims);
```

Updated `in()`:
```java
if (unit != null) {
    unit.validateConvert(targetUnit);
}
return siValue.divide(targetUnit.siFactor(), MathContext.DECIMAL128);
```

- [ ] **Step 5: Override validation hooks in USD (template for all currency UnitTypes)**

Use `ide_insert_member` on `USD` to add:

```java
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
```

Repeat for all 16 other currency UnitTypes (EUR, GBP, JPY, CHF, CAD, AUD, CNY, KRW, INR, BRL, MXN, SGD, HKD, SEK, NOK, NZD).

Consider extracting a shared `AbstractCurrencyUnit` base class if the duplication is excessive:

```java
public abstract class AbstractCurrencyUnit implements UnitType<Currency> {
    @Override
    public BigDecimal siFactor() { return BigDecimal.ONE; }
    @Override
    public DimensionVector dimensionVector() { return DimensionVector.of(Currency.class); }
    @Override
    public void validateAdd(UnitType<Currency> other) {
        if (this != other) throw new CurrencyMismatchException(this, other);
    }
    @Override
    public void validateConvert(UnitType<Currency> target) {
        throw new UnsupportedOperationException(
            "Currency conversion requires ExchangeRateProvider — use CurrencyOps.convert()");
    }
}
```

Then each UnitType becomes: `public class USD extends AbstractCurrencyUnit { public static final USD INSTANCE = new USD(); }`

- [ ] **Step 6: Run tests**

Run: `mvn test -Dtest=CurrencyUnitsTest -pl mvel3-core`
Expected: PASS (including crossCurrencyAddThrows and currencyInThrows)

- [ ] **Step 7: Verify existing tests still pass**

Run: `mvn test -pl mvel3-core`
Expected: PASS — validation hooks are no-ops for all non-currency UnitTypes

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/UnitType.java mvel3-core/src/main/java/org/mvel3/units/Quantity.java mvel3-core/src/main/java/org/mvel3/units/currency/ mvel3-core/src/test/java/org/mvel3/units/currency/
git commit -m "feat: add UnitType validation hooks, wire into Quantity, implement currency guards Refs #608"
```

---

## Batch 2: Transpiler — currency-aware `#` and cross-currency error detection

After this batch: MVEL expressions with currency literals compile and run. Cross-currency `+` produces a compile error. `50eur#usd` generates `CurrencyOps.convert()` with the provider from context.

### Task 4: Provider discovery in TranspilerContext

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java:42-191`
- Test: `mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyTranspilerTest.java`

**Interfaces:**
- Consumes: `TranspilerContext`, `CompilerParameters`, `ExchangeRateProvider`
- Produces: `TranspilerContext.getExchangeRateProviderVar() → Optional<String>` (returns the variable name of the discovered provider)

- [ ] **Step 1: Write failing test for provider discovery**

```java
package org.mvel3.units.currency;

import org.mvel3.MVELCompilerTest;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

class CurrencyTranspilerTest {
    @Test
    void sameCurrencyAddition() {
        var evaluator = org.mvel3.MVEL.map()
            .variable("a", java.math.BigDecimal.class)
            .expression("import static org.mvel3.units.currency.CurrencyUnits.*; a#usd + 50usd")
            .compile();
        var result = evaluator.eval(Map.of("a", new BigDecimal("100")));
        // This tests that same-currency addition compiles and runs
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=CurrencyTranspilerTest#sameCurrencyAddition -pl mvel3-core`
Expected: FAIL — verify the specific failure mode (likely missing provider discovery)

- [ ] **Step 3: Add provider discovery to TranspilerContext**

Use `ide_insert_member` to add a field and method to `TranspilerContext`:

```java
private String exchangeRateProviderVar;

public Optional<String> getExchangeRateProviderVar() {
    return Optional.ofNullable(exchangeRateProviderVar);
}
```

Add provider scanning logic to the constructor or a lazy init method. Scan `evaluatorInfo` declared variable types for any type that implements `ExchangeRateProvider`. Use the type solver to check the type hierarchy.

The scanning should happen after the type solver is configured. For each declared variable, resolve its type and check if it's assignable to `ExchangeRateProvider`. Store the variable name. If two+ variables match, store an error state.

- [ ] **Step 4: Run test**

Run: `mvn test -Dtest=CurrencyTranspilerTest -pl mvel3-core`

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyTranspilerTest.java
git commit -m "feat: add ExchangeRateProvider discovery in TranspilerContext Refs #608"
```

### Task 5: Hash-tag rewriter — currency exchange via `#`

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:229-241`
- Test: `mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyTranspilerTest.java`

**Interfaces:**
- Consumes: `TranspilerContext.getExchangeRateProviderVar()`, `CurrencyOps.convert()`, resolved static methods
- Produces: Generated Java that calls `CurrencyOps.convert(expr, TARGET.INSTANCE, providerVar)` for cross-currency `#` expressions

- [ ] **Step 1: Write failing test for cross-currency `#` conversion**

Add to `CurrencyTranspilerTest`:

```java
@Test
void crossCurrencyHashConversion() {
    ExchangeRateProvider provider = (from, to) -> {
        if (from == EUR.INSTANCE && to == USD.INSTANCE) return new BigDecimal("1.08");
        if (from == to) return BigDecimal.ONE;
        throw new IllegalArgumentException("No rate");
    };

    var evaluator = org.mvel3.MVEL.map()
        .variable("fx", ExchangeRateProvider.class)
        .expression("import static org.mvel3.units.currency.CurrencyUnits.*; 50eur#usd")
        .compile();
    var result = evaluator.eval(Map.of("fx", provider));
    // result should be Quantity<Currency> with 54.00 USD
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=CurrencyTranspilerTest#crossCurrencyHashConversion -pl mvel3-core`
Expected: FAIL — hash tag generates `usd(eur("50"))` which is a type error

- [ ] **Step 3: Modify HashTagExpr case in MVELToJavaRewriter**

In the `"HashTagExpr"` case (line 229), after the existing rewrite logic, add type-aware detection:

1. After `rewriteNode(hashTag.getExpression())`, attempt to resolve the type of the inner expression
2. If the resolved type is `Quantity<Currency>` (check via `describe()` containing `Quantity` and `Currency`)
3. And the tag name resolves to a currency alias method (check `resolvedStaticMethods` for the tag, then check if the method's return type is `Quantity<Currency>` and the method is in a `CurrencyUnits`-like container)
4. Then instead of `tag(expr)`, generate: `CurrencyOps.convert(expr, TAG.INSTANCE, providerVar)`

The generated code is a `MethodCallExpr` with scope `CurrencyOps`, method name `convert`, and three arguments: the inner expression, a `FieldAccessExpr` for `TAG.INSTANCE`, and a `NameExpr` for the provider variable.

If no provider is in scope (`getExchangeRateProviderVar()` is empty), throw a compile error.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -Dtest=CurrencyTranspilerTest#crossCurrencyHashConversion -pl mvel3-core`
Expected: PASS

- [ ] **Step 5: Add test for same-currency `#` no-op**

```java
@Test
void sameCurrencyHashIsNoOp() {
    var evaluator = org.mvel3.MVEL.map()
        .expression("import static org.mvel3.units.currency.CurrencyUnits.*; 50usd#usd")
        .compile();
    var result = evaluator.eval(Map.of());
    // Should work without a provider — same currency
}
```

- [ ] **Step 6: Add test for missing provider compile error**

```java
@Test
void crossCurrencyHashWithoutProviderFails() {
    assertThatThrownBy(() ->
        org.mvel3.MVEL.map()
            .expression("import static org.mvel3.units.currency.CurrencyUnits.*; 50eur#usd")
            .compile()
    ).hasMessageContaining("ExchangeRateProvider");
}
```

- [ ] **Step 7: Run all currency tests**

Run: `mvn test -Dtest=CurrencyTranspilerTest -pl mvel3-core`
Expected: PASS

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyTranspilerTest.java
git commit -m "feat: hash-tag rewriter generates CurrencyOps.convert for cross-currency # expressions Refs #608"
```

### Task 6: OverloadRewriter — cross-currency `+` compile error

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:85-131`
- Test: `mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyTranspilerTest.java`

**Interfaces:**
- Consumes: `OverloadRewriter.quantityOverload`, `TranspilerContext`, resolved types
- Produces: Compile error for cross-currency `+`/`-`, pass-through for same-currency

- [ ] **Step 1: Write failing test for cross-currency addition compile error**

Add to `CurrencyTranspilerTest`:

```java
@Test
void crossCurrencyAdditionIsCompileError() {
    assertThatThrownBy(() ->
        org.mvel3.MVEL.map()
            .variable("fx", ExchangeRateProvider.class)
            .expression("import static org.mvel3.units.currency.CurrencyUnits.*; 100usd + 50eur")
            .compile()
    ).hasMessageContaining("cross-currency");
}

@Test
void crossCurrencyWithExplicitConversionWorks() {
    ExchangeRateProvider provider = (from, to) -> {
        if (from == EUR.INSTANCE && to == USD.INSTANCE) return new BigDecimal("1.08");
        if (from == to) return BigDecimal.ONE;
        throw new IllegalArgumentException("No rate");
    };

    var evaluator = org.mvel3.MVEL.map()
        .variable("fx", ExchangeRateProvider.class)
        .expression("import static org.mvel3.units.currency.CurrencyUnits.*; 100usd + 50eur#usd")
        .compile();
    var result = evaluator.eval(Map.of("fx", provider));
    // Should work: EUR converted to USD first, then added
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=CurrencyTranspilerTest#crossCurrencyAdditionIsCompileError -pl mvel3-core`
Expected: FAIL — currently compiles without error

- [ ] **Step 3: Modify quantityOverload in OverloadRewriter**

In the `quantityOverload` function, before the existing `switch (e.getOperator())`, add currency detection:

1. Check if the left type's generic parameter is `Currency` (inspect `ResolvedType.describe()` for `Quantity<...Currency...>`)
2. If both sides are `Quantity<Currency>`, check if they have the same concrete currency unit
3. For `PLUS`/`MINUS` with different concrete currencies → throw compile error
4. For same currency or non-currency quantities → continue with existing logic

The concrete currency detection requires tracking which alias created the quantity. When the transpiler cannot determine concrete currencies (generic `Quantity<Currency>` from a method return), generate `left.add(right)` and let the runtime validation hook handle it.

- [ ] **Step 4: Run tests**

Run: `mvn test -Dtest=CurrencyTranspilerTest -pl mvel3-core`
Expected: PASS

- [ ] **Step 5: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: PASS — no regressions

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyTranspilerTest.java
git commit -m "feat: OverloadRewriter detects cross-currency addition and emits compile error Refs #608"
```

---

## Batch 3: Rate modifiers and unit preservation

After this batch: Rate modifiers (`#ph`, `#pd`, `#ps`, `#pm`) work with any dimension. Currency identity is preserved through dimension algebra. Full feature complete.

### Task 7: Rate modifiers

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/rates/RateModifiers.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/rates/RateModifiersTest.java`

**Interfaces:**
- Consumes: `Quantity<D>`, `Quantity.divideBy()`, temporal units (Hours, Days, Seconds, Minutes)
- Produces: `RateModifiers.ph(Quantity<D>) → Quantity<?>`, `.pd()`, `.ps()`, `.pm()` (static methods)

- [ ] **Step 1: Write failing test for per-hour rate modifier**

```java
package org.mvel3.units.rates;

import org.junit.jupiter.api.Test;
import org.mvel3.units.DimensionVector;
import org.mvel3.units.currency.Currency;
import org.mvel3.units.Time;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mvel3.units.currency.CurrencyUnits.*;
import static org.mvel3.units.rates.RateModifiers.*;

class RateModifiersTest {
    @Test
    void perHourCurrency() {
        var rate = ph(usd("50"));
        // DimensionVector should be {Currency:1, Time:-1}
        DimensionVector expected = DimensionVector.of(Currency.class).divide(DimensionVector.of(Time.class));
        assertThat(rate.dims()).isEqualTo(expected);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=RateModifiersTest#perHourCurrency -pl mvel3-core`
Expected: FAIL — RateModifiers does not exist

- [ ] **Step 3: Implement RateModifiers**

Use `ide_create_file` for `mvel3-core/src/main/java/org/mvel3/units/rates/RateModifiers.java`:

```java
package org.mvel3.units.rates;

import org.mvel3.units.Dimension;
import org.mvel3.units.Quantity;
import org.mvel3.units.temporal.Days;
import org.mvel3.units.temporal.Hours;
import org.mvel3.units.temporal.Minutes;
import org.mvel3.units.temporal.Seconds;

public class RateModifiers {
    public static <D extends Dimension> Quantity<?> ph(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", Hours.INSTANCE));
    }
    public static <D extends Dimension> Quantity<?> pd(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", Days.INSTANCE));
    }
    public static <D extends Dimension> Quantity<?> ps(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", Seconds.INSTANCE));
    }
    public static <D extends Dimension> Quantity<?> pm(Quantity<D> q) {
        return q.divideBy(Quantity.of("1", Minutes.INSTANCE));
    }
}
```

Note: temporal UnitTypes (Hours, Seconds, etc.) may not be singletons yet. If they use `new Hours()` pattern, either make them singletons too or use `new Hours()` inline. Check the existing pattern and follow it.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -Dtest=RateModifiersTest#perHourCurrency -pl mvel3-core`
Expected: PASS

- [ ] **Step 5: Add transpiler test for `#ph` modifier**

Add to `CurrencyTranspilerTest`:

```java
@Test
void rateModifierPerHour() {
    var evaluator = org.mvel3.MVEL.map()
        .expression("import static org.mvel3.units.currency.CurrencyUnits.*; import static org.mvel3.units.rates.RateModifiers.*; 50usd#ph")
        .compile();
    var result = evaluator.eval(Map.of());
    // Should produce Quantity with CurrencyPerTime dimension
}
```

- [ ] **Step 6: Run all tests**

Run: `mvn test -Dtest="RateModifiersTest,CurrencyTranspilerTest" -pl mvel3-core`
Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/rates/ mvel3-core/src/test/java/org/mvel3/units/rates/ mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyTranspilerTest.java
git commit -m "feat: add RateModifiers (ph, pd, ps, pm) for per-time rate expressions Refs #608"
```

### Task 8: Unit preservation through dimension algebra

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/units/Quantity.java:46-56`
- Test: `mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyUnitsTest.java`

**Interfaces:**
- Consumes: `Quantity.multiplyBy()`, `Quantity.divideBy()`, `DimensionVector`
- Produces: Updated `multiplyBy`/`divideBy` that preserve the unit when the result dimension collapses to a single base dimension matching one operand

- [ ] **Step 1: Write failing test for unit preservation**

Add to `CurrencyUnitsTest`:

```java
@Test
void unitPreservedThroughAlgebra() {
    var rate = RateModifiers.ph(usd("75"));  // CurrencyPerTime
    var hours = Quantity.of("8", new Hours());
    var cost = rate.multiplyBy(hours);  // Should collapse to Currency with USD unit
    assertThat(cost.unit()).isSameAs(USD.INSTANCE);
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -Dtest=CurrencyUnitsTest#unitPreservedThroughAlgebra -pl mvel3-core`
Expected: FAIL — `cost.unit()` returns null

- [ ] **Step 3: Modify Quantity.multiplyBy() and divideBy()**

Use `ide_replace_member` on `Quantity.multiplyBy()`. After computing `resultDims`, check if the result maps to a single base dimension. If it does and one operand's unit belongs to that dimension, carry forward that unit:

```java
BigDecimal resultSi = siValue.multiply(other.siValue);
DimensionVector resultDims = dims.multiply(other.dims);
UnitType<?> resultUnit = null;
if (unit != null && resultDims.equals(unit.dimensionVector())) {
    resultUnit = unit;
} else if (other.unit() != null && resultDims.equals(other.unit().dimensionVector())) {
    resultUnit = other.unit();
}
return new Quantity<>(resultSi, resultUnit, resultDims);
```

Apply the same logic to `divideBy()`.

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -Dtest=CurrencyUnitsTest#unitPreservedThroughAlgebra -pl mvel3-core`
Expected: PASS

- [ ] **Step 5: Verify no regressions**

Run: `mvn test -pl mvel3-core`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Quantity.java mvel3-core/src/test/java/org/mvel3/units/currency/CurrencyUnitsTest.java
git commit -m "feat: preserve unit identity through dimension algebra when result collapses to base dimension Refs #608"
```

---

## References

- [2026-12-09-currency-exchange-rates-design.md](../specs/issue-608-currency-exchange-rates/2026-12-09-currency-exchange-rates-design.md) — design spec
- `mvel3-core/src/main/java/org/mvel3/units/UnitType.java` — interface to extend with validation hooks
- `mvel3-core/src/main/java/org/mvel3/units/Quantity.java` — record to modify (add, in, multiplyBy, divideBy)
- `mvel3-core/src/main/java/org/mvel3/units/DimensionRegistry.java:14-16` — register Currency
- `mvel3-core/src/main/java/org/mvel3/transpiler/OverloadRewriter.java:85-131` — quantityOverload to extend
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:229-241` — HashTagExpr case to extend
- `mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java` — provider discovery
- `mvel3-core/src/main/java/org/mvel3/units/temporal/` — pattern reference for UnitType implementations
- [GitHub #608](https://github.com/mvel/mvel/issues/608) — focal issue
