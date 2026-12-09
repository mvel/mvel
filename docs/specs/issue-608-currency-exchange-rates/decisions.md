# Decisions — Currency with Exchange Rates

## D1: Bypass SI pathway for currency conversions

**Choice:** Currency conversions go through the exchange rate provider directly. `siFactor()` stays constant (1.0 for the base currency). Provider is only invoked for explicit cross-currency operations.
**Alternatives:**
- Dynamic siFactor — provider supplies siFactor at runtime, making UnitType stateful. Simpler integration but breaks the constant-factor contract that all other dimensions rely on.
- Hybrid snapshot — siFactor holds a snapshot rate set at creation time, provider consulted for fresh rates on explicit conversions. Mixes two truth sources.
**Rationale:** `UnitType.siFactor()` is a pure constant everywhere in the framework. Making it dynamic for currency would violate this contract and require all `Quantity` operations to handle the possibility of stale or mutable factors. Bypassing SI keeps the framework clean and makes provider usage explicit in generated code.
**Trade-offs:** Currency `Quantity` objects store raw values in their original currency, not normalised to an SI base. Cross-currency arithmetic requires the provider — cannot be done by comparing SI values.
**Sources:** Issue #608; existing UnitType contract in org.mvel3.units.UnitType
**Exploration:** quick
**Status:** captured

## D2: Left operand determines result currency

**Choice:** Cross-currency arithmetic expresses the result in the left operand's currency. `100usd + 50eur` → result in USD.
**Alternatives:**
- Explicit target required — `(100usd + 50eur).in(gbp)` required, compile error without. Safest but verbose for the common case.
- Base currency — result always in a configured base currency. Simple rule but surprising behaviour.
**Rationale:** Matches natural left-to-right reading order. The left operand is the "context" of the expression — adding EUR to a USD amount naturally gives a USD result. Unambiguous without extra syntax.
**Trade-offs:** Right operand's currency is "lost" in the result type. Users who want the result in a third currency must chain `.in(gbp)`.
**Sources:** Issue #608; common convention in financial libraries
**Exploration:** quick
**Status:** captured

## D3: Pair-based exchange rate provider interface

**Choice:** `BigDecimal rate(UnitType<Currency> from, UnitType<Currency> to)` — returns the conversion rate between any two currencies. Provider handles base-currency math internally.
**Alternatives:**
- Base-relative — `BigDecimal toBase(UnitType<Currency> currency)` — simpler provider implementation but forces two conversions for non-base pairs and exposes internal base currency choice.
- Amount-based — `BigDecimal convert(BigDecimal amount, from, to)` — provider owns full arithmetic including rounding. Most flexible but provider owns too much logic.
**Rationale:** Clean caller-side API. The transpiler-generated code calls `provider.rate(EUR, USD)`, multiplies, done. Provider implementors can internally use base-relative rates, triangulation, or direct pair lookups — the interface doesn't constrain the implementation.
**Trade-offs:** Provider must handle the case where `from == to` (should return 1.0). Two-step conversions (EUR→USD via EUR→GBP→USD) are the provider's internal concern.
**Sources:** Issue #608
**Exploration:** quick
**Status:** captured

## D4: Same-currency arithmetic needs no provider

**Choice:** Same-currency operations (`100usd + 50usd`) work without a provider — just plain BigDecimal arithmetic. Provider is only required when currencies differ.
**Alternatives:**
- Always require provider — any currency operation requires a provider in scope. Simpler compile-time rule but unnecessarily restrictive.
**Rationale:** No conversion is needed for same-currency ops. Requiring a provider would force boilerplate on simple expressions. The transpiler can distinguish same vs cross-currency at compile time because it knows the concrete UnitType of each operand.
**Trade-offs:** The transpiler must do more work — it needs to compare concrete unit types, not just dimensions. When operand types are unknown at compile time (e.g., `Quantity<Currency>` without a concrete unit), the transpiler must be conservative.
**Sources:** Issue #608
**Exploration:** quick
**Status:** captured

## D5: Provider discovery via marker interface

**Choice:** Provider implements `ExchangeRateProvider` marker interface. The transpiler detects it from declared variable types — no special builder method needed. `MVEL.map().variable("fx", MyRateProvider.class)` works because the type solver sees the interface.
**Alternatives:**
- Explicit builder method — `MVEL.map().exchangeRateProvider("fx", ...)` — more discoverable but adds currency-specific API surface to the general builder.
- Annotation metadata — `Provider.of(Currency.class)` annotation on variable declaration — most flexible but most complex.
**Rationale:** The type solver already resolves variable types. Checking whether a type implements `ExchangeRateProvider` is a standard type hierarchy query — no new mechanism needed. Keeps the builder API generic. Any variable whose type implements the interface is automatically a provider candidate.
**Trade-offs:** Less discoverable than a dedicated builder method — users must know to implement the interface. Mitigated by documentation and compile-time error messages.
**Sources:** Issue #608; DimensionRegistry pattern for annotation-based discovery
**Exploration:** quick
**Status:** captured

## D6: Two provider strategies — implicit context + explicit `using` override

**Choice:** Two complementary strategies: (1) implicit provider from a context variable whose type implements `ExchangeRateProvider`, (2) explicit `using fx` clause to override per-expression.
**Alternatives:**
- Implicit only — simpler but no way to disambiguate when multiple providers exist.
- Explicit only — always requires `using` clause, verbose for the common case.
**Rationale:** Implicit handles the 90% case cleanly. Explicit handles disambiguation and per-expression override. Compile-time rules: zero providers + cross-currency op = error; two+ providers without `using` = error; `using` always wins when present.
**Trade-offs:** `using` is new expression-level syntax that the ANTLR grammar must support. The transpiler must resolve the `using` clause to the named variable and verify it implements `ExchangeRateProvider`.
**Depends on:** D5 (marker interface for provider discovery)
**Sources:** Issue #608; conversation with user exploring provider binding approaches
**Exploration:** quick
**Status:** captured

## D7: Transpiler rewrites cross-currency ops to CurrencyOps utility calls

**Choice:** The transpiler detects cross-currency `Quantity<Currency>` operations and rewrites them to static `CurrencyOps.add(left, right, provider)` calls. Same-currency ops remain plain `Quantity.add()`.
**Alternatives:**
- Runtime Quantity.add() overload with provider parameter — couples core Quantity type to currency-specific provider concept.
- CurrencyQuantity subclass overriding add()/subtract() — introduces inheritance where composition is cleaner, and Quantity is a record (no inheritance).
**Rationale:** Keeps `Quantity` clean and stateless. The OverloadRewriter already does this kind of dispatch for other operator types. `CurrencyOps` is a utility class parallel to existing patterns. Generated code is explicit about where the provider is used.
**Trade-offs:** Cross-currency arithmetic generates different code than same-dimension arithmetic for all other units. The transpiler must special-case the Currency dimension.
**Depends on:** D1 (bypass SI), D4 (same-currency needs no provider)
**Sources:** Issue #608; existing OverloadRewriter dispatch pattern
**Exploration:** deep-analysis
**Status:** captured

## D8: Ship common ISO 4217 currencies as built-in UnitTypes

**Choice:** MVEL3 ships a `CurrencyUnits` class with common ISO 4217 currencies (USD, EUR, GBP, JPY, CHF, CAD, AUD, CNY, etc.) and their lowercase aliases. Host applications can extend with additional currencies.
**Alternatives:**
- Framework only — ship Currency dimension + ExchangeRateProvider interface + example. Host provides all currency definitions. Loses out-of-the-box value.
- ISO 4217 complete — ship all ~180 currencies. Large surface area and maintenance burden for rarely-used currencies.
**Rationale:** Consistent with MVEL3's vision of shipping value out of the box (see built-in type extensions roadmap). Common currencies cover the vast majority of use cases. The import mechanism means unused currencies add zero overhead.
**Trade-offs:** Must maintain the currency list. Currency codes are stable (ISO 4217 rarely changes) so maintenance is minimal.
**Sources:** Issue #608; [[mvel-builtin-type-extensions]] memory
**Exploration:** quick
**Status:** captured
