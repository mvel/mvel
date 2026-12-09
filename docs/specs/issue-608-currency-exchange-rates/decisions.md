# Decisions — Currency with Exchange Rates

## D1: Currency conversion is exchange, not unit conversion

**Choice:** Currency conversion is fundamentally different from physical unit conversion. Physical conversion is an identity transform (1 ft IS 0.3048 m — the quantities are the same thing). Currency conversion is an exchange (1 EUR costs 1.08 USD today — a market price, not a mathematical identity). The framework distinguishes these two operations even though both use the `#` operator.
**Alternatives:**
- Treat currency like any other dimension — siFactor-based conversion. Breaks because exchange rates are time-varying, context-dependent, and not identity transforms.
- Model currency as a separate concept outside the Dimension system — loses dimension algebra (`100usd / 5hr` → CurrencyPerTime).
**Rationale:** Currency must participate in the Dimension system for algebra to work, but its conversion mechanism is fundamentally different. The transpiler knows the difference (it knows the dimension of both operands) and generates different code: siFactor multiplication for physical units, provider-based exchange for currency.
**Trade-offs:** The transpiler must special-case the Currency dimension. This is acceptable because the distinction is real, not an implementation convenience.
**Sources:** Issue #608; JSR-354 (javax.money) — cross-currency addition throws MonetaryException; Martin Fowler's Money Pattern — assertion failure on cross-currency add; Kent Beck's Money Bag — defers cross-currency evaluation
**Exploration:** deep-analysis (internet research on established approaches)
**Status:** captured

## D2: Bypass SI pathway for currency

**Choice:** `siFactor()` = 1.0 for all currency UnitTypes. No SI normalisation. Currency quantities store raw values in their original currency.
**Alternatives:**
- Dynamic siFactor from provider — makes UnitType stateful, breaks the constant-factor contract.
- Snapshot rate at creation time — mixes two truth sources.
**Rationale:** `UnitType.siFactor()` is a pure constant everywhere in the framework. Currency doesn't have an SI base. Keeping siFactor at 1.0 preserves the contract and makes the bypass explicit.
**Trade-offs:** Cross-currency operations cannot use the SI normalisation path. All cross-currency logic goes through the provider.
**Depends on:** D1 (conversion is exchange, not unit conversion)
**Sources:** Issue #608; org.mvel3.units.UnitType contract
**Exploration:** quick
**Status:** captured

## D3: Cross-currency addition is a compile error

**Choice:** `100usd + 50eur` is a compile error. Cross-currency operands must be explicitly converted first: `100usd + 50eur#usd`. Same-currency addition (`100usd + 50usd`) works without conversion or provider.
**Alternatives:**
- Left-operand-wins implicit conversion — `100usd + 50eur` silently converts EUR to USD. Violates commutativity (`a + b ≠ b + a`), no established financial library does this.
- Always require provider — even same-currency ops need a provider. Unnecessarily restrictive.
**Rationale:** Every serious financial library (JSR-354, Fowler's Money, Kent Beck's TDD Money) treats cross-currency addition as an error or defers it. The non-commutativity of implicit conversion is a correctness hazard. Making it a compile error forces the developer to think about which rate is applied and to which amount. Same-currency ops are plain BigDecimal arithmetic — no provider needed.
**Trade-offs:** More verbose for cross-currency expressions. Acceptable because the verbosity reflects real complexity.
**Sources:** JSR-354 throws MonetaryException on currency mismatch; Fowler's Money asserts same currency; Kent Beck's Money Bag defers evaluation
**Exploration:** deep-analysis (internet research, first-principles revision)
**Status:** revised (was: left-operand-wins)

## D4: `#` as currency conversion syntax

**Choice:** `50eur#usd` converts EUR to USD using the exchange rate provider. The `#` operator already handles type/unit transformations; currency exchange is a new case. The transpiler detects that the left side is `Quantity<Currency>` and the right side is a different currency alias, and generates `CurrencyOps.convert(eur("50"), USD, provider)`.
**Alternatives:**
- `.in(usd)` method call — `.in()` on Quantity uses siFactor internally, which is 1.0 for all currencies. Would need a new overload accepting a provider, polluting the core type.
- New `exchange()` method — introduces currency-specific API on a generic type.
**Rationale:** `#` is MVEL3's universal qualifier/converter. `50eur#usd` reads naturally as "50 euros as US dollars." Uses existing syntax — no new grammar. The transpiler already rewrites `#` expressions; this is just a new rewrite case where it generates provider-aware code instead of siFactor arithmetic.
**Trade-offs:** `#` now has two semantics under the hood (constant conversion for physical units, provider-based exchange for currency). The user doesn't see the difference — it's the transpiler's concern.
**Depends on:** D1 (conversion is exchange), D2 (SI bypass)
**Sources:** Existing `#` operator semantics (unit-design-decisions memory); hash-tag chaining from #603 decisions (D3)
**Exploration:** quick (natural extension of existing mechanism)
**Status:** captured

## D5: One provider per scope, no `using` keyword

**Choice:** Exactly one `ExchangeRateProvider` in scope, discovered via marker interface on context variable types. Zero providers + cross-currency `#` conversion = compile error. Two+ providers = compile error (ambiguous). No `using` keyword.
**Alternatives:**
- `using fx` per-expression override — adds grammar complexity (new keyword, scoping rules, precedence, keyword collision risk) for an edge case. Multiple providers in the same scope is an architecture problem, not an expression syntax problem.
- Explicit builder method — `MVEL.map().exchangeRateProvider("fx", ...)` — adds currency-specific API surface to the general builder.
**Rationale:** An exchange rate is a property of the evaluation context, not of individual expressions. Having two exchange rate providers is like having two clocks — pick one. The type solver already resolves variable types; checking for `ExchangeRateProvider` is a standard type hierarchy query. If you need a different provider for a sub-context, restructure your context.
**Trade-offs:** Cannot use different providers in the same expression. Acceptable for the 99% case. For the 1% case, use explicit Java (`CurrencyOps.convert(...)` with a named provider).
**Sources:** Issue #608; DimensionRegistry pattern for interface-based discovery
**Exploration:** deep-analysis (first-principles analysis of `using` necessity)
**Status:** revised (was: two strategies with `using` override)

## D6: Pair-based exchange rate provider interface

**Choice:** `BigDecimal rate(UnitType<Currency> from, UnitType<Currency> to)` — returns the conversion rate between any two currencies.
**Alternatives:**
- Base-relative — simpler provider implementation but forces two conversions for non-base pairs.
- Amount-based — provider owns full arithmetic including rounding. Too much logic in the provider.
**Rationale:** Clean caller-side API. Provider implementors can internally use base-relative rates, triangulation, or direct pair lookups. Ship an `AbstractBaseRelativeProvider` that implements pair-based via triangulation so implementors only supply `rateToBase(currency)`.
**Trade-offs:** Provider must handle `from == to` (should return 1.0). Triangulation is the provider's internal concern.
**Sources:** Issue #608; decision review R1-07 suggestion for abstract base class
**Exploration:** quick
**Status:** captured

## D7: Transpiler rewrites `#` and arithmetic for currency

**Choice:** The transpiler detects currency operations and generates appropriate code: (1) `50eur#usd` → `CurrencyOps.convert(eur("50"), USD, provider)`, (2) same-currency `+` → `left.add(right)` (plain Quantity arithmetic), (3) cross-currency `+` → compile error.
**Alternatives:**
- Runtime Quantity.add() overload with provider — couples core type to currency concept.
- CurrencyQuantity subclass — Quantity is a record, no inheritance.
**Rationale:** Keeps `Quantity` clean and stateless. The OverloadRewriter already does dimension-aware dispatch. `CurrencyOps` is a utility class parallel to existing patterns. Generated code is explicit about where the provider is used.
**Trade-offs:** The transpiler must distinguish same-currency from cross-currency at compile time. When operand types are `Quantity<Currency>` without concrete unit proof, the transpiler requires a provider in scope and generates a runtime unit-equality check.
**Depends on:** D2 (SI bypass), D3 (cross-currency = error), D4 (`#` conversion), D5 (provider discovery)
**Sources:** Issue #608; existing OverloadRewriter dispatch pattern
**Exploration:** deep-analysis
**Status:** revised (was: CurrencyOps.add for cross-currency arithmetic)

## D8: Runtime guards for Java API callers

**Choice:** `Quantity.add()` on two `Quantity<Currency>` with different units throws at runtime. `Quantity.in()` on Currency throws at runtime. These are safety nets for Java callers who bypass the transpiler.
**Alternatives:**
- Silent wrong results — current behaviour if siFactor=1.0 for all currencies. Quantity.add() sums raw values without conversion, producing garbage for cross-currency.
- Separate MonetaryAmount type — enforces same-currency at the Java type level. Loses dimension algebra integration.
**Rationale:** The transpiler catches cross-currency misuse at compile time. But `Quantity` is a public Java API. Java callers must get a clear error, not silently wrong arithmetic. Fail-fast mirrors the compile-time error MVEL users get.
**Trade-offs:** Quantity.add() gains a currency-specific runtime check. This is a small cost for preventing silent correctness bugs. The check is: if dimension is Currency AND units differ → throw.
**Sources:** Decision review R1-01, R1-02 (silent correctness bug in Java API)
**Exploration:** quick (clear gap identified by review)
**Status:** captured

## D9: Ship common currencies and rate modifiers

**Choice:** MVEL3 ships: (1) `CurrencyUnits` class with common ISO 4217 currencies (USD, EUR, GBP, JPY, CHF, CAD, AUD, CNY, etc.) and lowercase aliases, (2) built-in rate modifiers (`ph`, `pd`, `ps` — per hour/day/second) as imported static methods that work with any dimension via `#`.
**Alternatives:**
- Framework only — ship interfaces and examples. Loses out-of-the-box value.
- ISO 4217 complete — all ~180 currencies. Maintenance burden for rarely-used currencies.
- Rate modifiers as follow-up — orthogonal to currency but natural to include since `50usd#ph` (USD per hour) is a primary use case.
**Rationale:** Consistent with MVEL3's vision of shipping value out of the box. Rate modifiers are general-purpose (`#ph` works on any `Quantity<D>` → `Quantity<D/Time>`) but currency rates are the motivating use case. The import mechanism means unused aliases add zero overhead.
**Trade-offs:** Must maintain the currency list (stable — ISO 4217 rarely changes). Rate modifiers add a small API surface.
**Sources:** Issue #608; [[mvel-builtin-type-extensions]] memory
**Exploration:** quick
**Status:** revised (was: currencies only, rate modifiers added)
