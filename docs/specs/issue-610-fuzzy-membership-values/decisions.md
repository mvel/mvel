# Decisions — #610 Fuzzy Membership Values

## D1: Scope boundary with #611

**Choice:** Full fuzzy system in #610 — type, evaluation, operators, Drools integration. #611 handles the other three formalisms (probability, certainty factors, belief).
**Alternatives:**
- Type + evaluation only — operators deferred to #611
- Type + basic operators — Drools integration separate
**Rationale:** Fuzzy is the first and most complete formalism; delivering it end-to-end validates the full pattern before generalising in #611.
**Trade-offs:** Larger scope for #610; #611 may need to refactor if the pattern doesn't generalise.
**Sources:** #610 issue, #611 issue
**Exploration:** quick
**Status:** captured

## D2: FuzzyValue type representation

**Choice:** Standalone record — `FuzzyValue(double degree, String setName)` with its own algebra. Not a Quantity.
**Alternatives:**
- Quantity<FuzzyDimension> — forces Quantity semantics where they don't fit (add ≠ add)
- Extends Quantity with override — couples to Quantity internals
**Rationale:** A membership degree is dimensionless, bounded [0,1], and uses min/max algebra. Quantity's additive semantics are wrong for fuzzy.
**Trade-offs:** No free Quantity infrastructure (toString, comparisons). Must implement from scratch.
**Sources:** Quantity.java, Point.java (existing framework types)
**Exploration:** quick
**Status:** captured

## D3: Operator dispatch

**Choice:** `&&`/`||`/`!` on fuzzy values dispatch to min/max/complement via OverloadRewriter. Operators are operators — the type determines the semantics.
**Alternatives:**
- Named infix operators (AND/OR/NOT) — explicit but duplicates concepts
- Both named and symbolic — Drools offered both; regretted the duplication
**Rationale:** Same principle as `+` working for integers and quantities. Pluggable operator SPI lets users import AND as a named alternative if the community prefers.
**Trade-offs:** `&&` on fuzzy silently does min() — could surprise users who expect boolean. Mitigated by type safety.
**Sources:** Drools experience with AND vs &&, OverloadRewriter.java
**Exploration:** quick
**Status:** captured

## D4: Membership function registration

**Choice:** Provider pattern supporting both static (Java classes) and dynamic (data-driven, runtime-loaded) fuzzy sets.
**Alternatives:**
- Static imports only — can't handle dynamic/learned sets
- Registry-based only — loses compile-time safety for static sets
**Rationale:** Fuzzy sets can be learned from data, adjusted at runtime, or loaded from configuration. Same pattern as ExchangeRateProvider for currency.
**Trade-offs:** More complex than static-only; provider interface must be designed for both use cases.
**Sources:** ExchangeRateProvider, CurrencyOps.convert()
**Exploration:** quick
**Status:** captured

## D5: # modifier dispatch

**Choice:** Type-driven dispatch — the type of the left-hand expression determines `#` behaviour. Quantity<Currency>#tag → currency conversion, Quantity<Temperature>#tag → membership evaluation, etc.
**Alternatives:**
- Tag-namespace dispatch (`value#fuzzy:hot`) — explicit but verbose
- Keep special-casing — simple now, tech debt later
**Rationale:** Generalises the `#` modifier into a typed extension point. Each domain registers its `#` handler.
**Trade-offs:** Requires refactoring existing currency special-case logic to fit the general pattern.
**Sources:** MVELToJavaRewriter HashTagExpr handling
**Exploration:** quick
**Status:** captured

## D6: Cross-domain mixing

**Choice:** Degrees are universal — a [0,1] value regardless of domain. `hotness && humidity_high` → min(0.7, 0.8) = 0.7.
**Alternatives:**
- Type-safe per domain — FuzzyValue<Temperature> can't AND with FuzzyValue<Humidity>
**Rationale:** Combining conditions from different sensors/domains is the most common fuzzy reasoning pattern. The set name is metadata; the degree is what operators act on.
**Trade-offs:** No compile-time prevention of nonsensical combinations (but this is true of boolean conditions too).
**Sources:** Standard fuzzy logic textbooks
**Exploration:** quick
**Status:** captured

## D7: Imperfect operator prefix

**Choice:** `±` is the prefix for imperfect operators, not `~`. Already has support in the codebase for uncertain quantities.
**Alternatives:**
- `~` — currently in grammar but confuses people
**Rationale:** `±` is more widely understood as "approximate/uncertain". Consistent with existing ± variable support.
**Trade-offs:** Grammar may need updating if `~` prefix rules change to `±`.
**Sources:** Prior design decision, UncertainQuantity support
**Exploration:** quick
**Status:** captured

## D8: Package naming

**Choice:** `org.mvel3.imperfect` — "imperfect reasoning" is more encompassing than "probability" or "fuzzy". Fuzzy classes live here; #611 adds sibling types in the same package.
**Alternatives:**
- `org.mvel3.fuzzy` — too narrow, doesn't accommodate #611's formalisms
- `org.mvel3.probability` — also too narrow, and misleading for fuzzy/belief
**Rationale:** Imperfect reasoning is the established umbrella term covering fuzzy logic, probability, certainty factors, and belief functions.
**Trade-offs:** None significant.
**Sources:** Domain terminology, #611 scope
**Exploration:** quick
**Status:** captured

## D9: # modifier is coercion, not function application

**Choice:** `temperature#hot` is a coercion — "view this value through this lens" — producing a `FuzzyValue`. Same concept as `85#fahrenheit` (number → Quantity) and `50eur#usd` (Currency → Currency).
**Alternatives:**
- Dedicated symbol (`~`, `±`) for fuzzy evaluation — fragments the concept
- Function-only syntax (`hot(temperature)`) — works but loses the unified `#` framing
**Rationale:** All `#` uses share the pattern "value viewed through a lens." Unit, currency, type cast, and fuzzy membership are all lens types. The result type depends on the lens, not the operator. This is one concept, not a swiss-army knife.
**Trade-offs:** `#` does more than casting in the narrow sense — but the broader "coercion" framing holds.
**Sources:** Brainstorming discussion — reframing from "evaluation" to "coercion" resolved the coherence concern
**Exploration:** deep-analysis
**Status:** captured

## D10: Dual syntax — `#` and method call

**Choice:** Both `temperature#hot` (concise, provider from scope) and `climate.hot(temperature)` (explicit provenance) are valid. Same runtime mechanics.
**Alternatives:**
- `#` only — forces implicit provider discovery
- Method call only — loses conciseness in rule constraints
**Rationale:** `#` is natural in Drools constraints (`value#hot > 0.7`). Method calls are natural in general code where provenance matters. Both coexist without conflict.
**Trade-offs:** Two ways to do the same thing — but with different affordances for different contexts, not duplicated semantics.
**Sources:** Brainstorming discussion
**Exploration:** quick
**Status:** captured

## D11: Qualified fuzzy set names — grouped, not bare

**Choice:** Fuzzy sets should be namespaced: `temperature#climate.hot`, not `temperature#hot`. Bare names are too ambiguous. The provider name qualifies the set.
**Alternatives:**
- Bare names (`temperature#hot`) — ambiguous provenance, too magical
**Rationale:** Grouped names give clear provenance. `climate.hot` tells you which provider defines "hot." Consistent with method call syntax `climate.hot(temperature)`.
**Trade-offs:** Grammar needs extending — `expression HASH identifier DOT identifier` for qualified tags. Current grammar parses `temperature#climate.hot` as `(temperature#climate).hot`.
**Sources:** Brainstorming discussion
**Exploration:** quick
**Status:** captured — grammar change deferred to follow-up
