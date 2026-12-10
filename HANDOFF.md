# HANDOFF — mvel

## Last Session

Completed #608 (currency with exchange rates). Three follow-up issues filed: #615, #616, #617. Item marked done on branch, ready to land.

### #608 Summary

Currency support for MVEL3's unit framework — currency as a Dimension with provider-based exchange instead of siFactor conversion.

**Core types:** `Currency` dimension, `AbstractCurrencyUnit` base, 17 singleton UnitTypes (USD, EUR, GBP, JPY, CHF, CAD, AUD, CNY, KRW, INR, BRL, MXN, SGD, HKD, SEK, NOK, NZD), `CurrencyUnits` container, `ExchangeRateProvider` interface, `AbstractBaseRelativeProvider`, `CurrencyOps.convert()`.

**Framework changes:**
- `UnitType` gains `validateAdd()`/`validateConvert()` default no-op hooks
- `Quantity.add()`/`subtract()` call `validateAdd`; `Quantity.in()` calls `validateConvert`
- `Quantity.multiplyBy()`/`divideBy()` preserve unit through algebra via `resolveUnitForResult` + `isComponentOf`
- `DimensionRegistry` registers `Currency` as base dimension

**Transpiler:**
- `TranspilerContext` discovers `ExchangeRateProvider` from declared variable types (MAP and POJO contexts)
- HashTagExpr handler detects `Quantity<Currency>` → different currency alias and generates `CurrencyOps.convert(expr, TARGET.INSTANCE, providerVar)`
- Same-currency `#` detected via alias name matching and falls through to standard method call (no provider needed)

**Rate modifiers:** `RateModifiers` class with `ph`, `pd`, `ps`, `pm` — general-purpose per-time modifiers. `50usd#ph` → CurrencyPerTime.

**Tests:** 20 new tests (CurrencyUnitsTest: 6, CurrencyOpsTest: 4, CurrencyTranspilerTest: 5, RateModifiersTest: 5). Full suite: 2994 pass, 0 fail.

### Follow-up Issues

- **#615** — OverloadRewriter doesn't resolve return type of `CurrencyOps.convert()` in binary expressions. `usd("100") + 50eur#usd` keeps `+` instead of `.add()`.
- **#616** — Hash-tag disambiguation precedence rule not enforced. Built-in aliases avoid collisions; needs explicit precedence when host defines conflicting names.
- **#617** — Compile-time cross-currency `+` error. Currently detected at runtime via `validateAdd`; spec says transpiler should catch it.

### Next in Queue

#609 — type-safe tuples

### Context for Next Session

- The `validateAdd`/`validateConvert` hooks on `UnitType` are a general-purpose extension mechanism — any future dimension with similar constraints can use them
- The unit preservation through algebra (`resolveUnitForResult` + `isComponentOf` in Quantity) affects all dimensions, not just currency — verify no regressions in existing physical unit algebra
- Currency UnitTypes are singletons; physical UnitTypes are not yet — consider making them singletons for consistency in a future issue
