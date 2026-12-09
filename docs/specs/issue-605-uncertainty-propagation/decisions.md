# Decisions — #605 Uncertainty Propagation ± Operator

## D1: UncertainQuantity record shape — mixed precision

**Choice:** `record UncertainQuantity<D>(BigDecimal siValue, double siUncertainty, UnitType<D> unit, DimensionVector dims)`
**Alternatives:**
- All BigDecimal — consistent but slower; BigDecimal.sqrt() pretends uncertainty is exact when it isn't
- All double — loses exact arithmetic for the measured value
**Rationale:** Same coercion strategy as BigDecimal/BigInteger — use the right numeric type for the job. The value needs exact arithmetic (financial, engineering). Uncertainty is inherently approximate (1-2 sig figs meaningful) and propagation uses sqrt — a floating-point operation regardless.
**Trade-offs:** Mixed precision means `#uncertainty` converts double→BigDecimal at extraction time. Lossless for meaningful precision.
**Sources:** Quantity.java, Point.java (record pattern precedent), issue #577 (SI-internal storage)
**Exploration:** quick
**Status:** captured

## D2: ± lexer token and grammar precedence

**Choice:** `PLUS_MINUS : '±';` token, precedence between additive and shift (lower than `+`/`-`, higher than relational)
**Alternatives:**
- `~` as binary — already unary prefix in Java grammar (bitwise NOT), creates parse ambiguity
- `+-` two-char token — ambiguous with `a + -b`
- `+/-` three-char — ugly, three tokens to lex
- ASCII fallback alongside ± — added parser complexity for marginal benefit
**Rationale:** `±` (U+00B1) is unambiguous, universally understood, single codepoint. ANTLR handles Unicode natively. Lower precedence than arithmetic so `a + b ± c` → `(a + b) ± c`.
**Trade-offs:** Not on standard keyboards. macOS: Option+Shift+=. IDE support handles this.
**Sources:** Mvel3Lexer.g4 (POWER/HASH token pattern), Mvel3Parser.g4 (expression precedence levels), issue #605 rationale
**Exploration:** quick
**Status:** captured

## D3: Transpiler lowering of ±

**Choice:** `expr₁ ± expr₂` → `UncertainQuantity.of(expr₁, expr₂)` static factory call
**Alternatives:**
- Constructor call — less validation opportunity
- Pluggable operator SPI — ± is symbolic, not named; SPI is for `contains`/`strsim`-style operators
**Rationale:** Factory method validates same dimensions at construction. Follows Quantity.of() pattern. Visitor emits MethodCallExpr, same as `#` modifier lowering.
**Trade-offs:** None significant — factory is strictly better than constructor for validation.
**Sources:** Mvel3ToJavaParserVisitor (visitor lowering pattern), OperatorRegistry (pluggable SPI — not suitable)
**Exploration:** quick
**Status:** captured

## D4: Arithmetic propagation via OverloadRewriter

**Choice:** New overload function for `org.mvel3.units.UncertainQuantity` with method overloads for UQ×UQ, UQ×Q, UQ×scalar. Promotion: `UncertainQuantity.exact(quantity)` wraps with σ=0.
**Alternatives:**
- Wrapper approach (UncertainQuantity delegates to inner Quantity for value ops) — adds indirection, Quantity is a record so composition is awkward
- Single method with null uncertainty — loses type safety
**Rationale:** Follows Point's overload pattern exactly. Method overloads (`add(UncertainQuantity)` vs `add(Quantity)`) let the runtime skip propagation when right operand has no uncertainty. Promotion via `exact()` is explicit.
**Trade-offs:** More methods on the record than Quantity has, but each is simple.
**Sources:** OverloadRewriter (quantityOverload, pointOverload), Quantity.java (add/subtract/multiplyBy/divideBy)
**Exploration:** quick
**Depends on:** D1 (record shape determines method signatures)
**Status:** captured

## D5: # Modifiers via Uncertainties utility class

**Choice:** `Uncertainties.value(uq)` and `Uncertainties.uncertainty(uq)` as static methods, auto-imported. `#value` → `Quantity<D>`, `#uncertainty` → `Quantity<D>`.
**Alternatives:**
- Extend Spaces.java — Spaces handles Point↔Quantity; mixing concerns
- Instance methods on UncertainQuantity — breaks `#` modifier compile-time lowering pattern (must be static import)
**Rationale:** Parallel to Spaces.java for Point modifiers. `#` syntax rewrites to static method call. Separate class keeps concerns clean.
**Trade-offs:** New import needed. Auto-import mechanism already exists for Spaces.
**Sources:** Spaces.java (delta/point pattern), MVELToJavaRewriter (HashTagExpr handling)
**Exploration:** quick
**Status:** captured

## D6: Comparisons use central value only

**Choice:** `<`, `>`, `<=`, `>=`, `==`, `!=` on UncertainQuantity compare siValue, ignoring siUncertainty.
**Alternatives:**
- Statistical significance test — complex, probabilistic, non-deterministic
- Compile error forcing `#value` extraction — friction without safety benefit
- Overlap check — belongs to range/interval type (#606)
**Rationale:** Drools needs deterministic booleans from comparisons. Uncertainty is metadata about confidence, not a range constraint. Users who need range semantics should use #606.
**Trade-offs:** Silently ignores uncertainty in comparisons. Acceptable because the alternative (compile error) would force boilerplate `x#value > y#value` everywhere.
**Sources:** Issue #606 (range/interval types), Drools rules engine requirements
**Exploration:** quick
**Status:** captured

## D7: Point interaction — deferred

**Choice:** `Point ± Quantity` is a compile error. No UncertainPoint type in this issue.
**Alternatives:**
- UncertainPoint<D> now — doubles the type matrix (4 types × 4 operators = 64 combinations)
- Implicit Point→Quantity conversion — violates the Point/Quantity semantic distinction
**Rationale:** UncertainPoint is a niche use case with high combinatorial cost. Uncertain temperature measurements can use `20celsius#delta ± 0.5celsius#delta` to stay in Quantity space.
**Trade-offs:** Users can't write `20celsius ± 0.5celsius` directly. Must use `#delta` to work in Quantity space.
**Sources:** Issue #603 (Point vs Quantity type system), Point.java
**Exploration:** quick
**Depends on:** D1 (UncertainQuantity exists, UncertainPoint does not)
**Status:** captured
