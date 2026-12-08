# Decisions — Points vs Quantities Type System

## D1: Two separate types for affine and vector spaces

**Choice:** Separate `Point<D>` and `Quantity<D>` record types
**Alternatives:**
- Single `Quantity<D>` with an `isPoint` boolean flag — weaker compile-time safety, Java downstream code loses the distinction
- Affine trait on `UnitType` with `PointCelsius`/`DeltaCelsius` variants — doubles unit implementations, conflates scale with space
**Rationale:** The mathematical structure has two distinct objects (positions and displacements). Two types maps directly to the mathematics and gives compile-time enforcement via Java's type system. The transpiler, the OverloadRewriter, and downstream Java code all see the distinction at the type level.
**Trade-offs:** Two parallel types share most infrastructure (Dimension, UnitType, DimensionVector). Some duplication in the record definitions.
**Sources:** mp-units C++ `quantity` vs `quantity_point`; Wolfram Language `DegreesCelsius` vs `DegreesCelsiusDifference`
**Exploration:** deep-analysis
**Status:** captured

## D2: Alias convention — natural default per dimension

**Choice:** Each unit alias returns its dimension's natural default space. Temperature aliases return `Point<Temperature>`. Temporal aliases return `Quantity<Time>`.
**Alternatives:**
- Dual aliases for every unit (`celsius` + `delta_celsius`) — naming proliferation, doubles the alias surface
- Always-explicit wrappers (mp-units style `point<deg_C>(20)` / `delta<deg_C>(3)`) — verbose for the common case
**Rationale:** The common case should be clean syntax. Temperature readings (Points) are far more common than temperature differences. Durations (Quantities) are far more common than time instants. The return type of the alias IS the declaration — no annotations needed.
**Trade-offs:** Users must know the default for each dimension. Mitigated by the type solver catching misuse at compile time.
**Sources:** Pint's `degC` (absolute) vs `delta_degC` (difference) convention
**Exploration:** quick
**Status:** captured

## D3: Hash-tag chaining for space modifiers

**Choice:** `20celsius#delta` syntax using existing `#` postfix operator to chain space modifiers
**Alternatives:**
- `delta(20celsius)` function wrapper — requires transpiler-intrinsic recognition of `delta()` as a special construct
- `20delta_celsius` bare suffix with prefixed alias name — ugly as bare suffix, naming proliferation
**Rationale:** The `#` operator already exists as postfix function application (`5#s` → `s("5")`). Chaining `expr#modifier` → `modifier(expr)` is a natural extension. Reads left-to-right: "20 celsius, delta." No new syntax needed.
**Trade-offs:** Requires the hash-tag rewriter to pass expressions through (not just convert to string) when the left side is already a resolved expression. This should work with the existing rewriter pipeline.
**Sources:** User-proposed during brainstorming
**Exploration:** quick
**Status:** captured

## D4: Space modifiers are imported static methods

**Choice:** `delta()` and `point()` are regular imported static methods, not language keywords or transpiler-intrinsics
**Alternatives:**
- Built-in transpiler keywords — not extensible, special-cased
- Annotation-based markers — adds complexity without benefit
**Rationale:** Same import mechanism as unit aliases. Type-safe via method signatures: `delta(Point<D>) → Quantity<D>`, `point(Quantity<D>) → Point<D>`. The Java type system enforces composition rules: `delta(delta(x))` fails because `delta(Quantity<D>)` has no overload. Fully extensible — domains can define custom modifiers.
**Trade-offs:** Requires `import static org.mvel3.units.Spaces.*` (or equivalent) to use `#delta`. Not available without the import.
**Depends on:** D3 (hash-tag chaining syntax)
**Sources:** User insight: "these should be imported, so extensible"
**Exploration:** quick
**Status:** captured

## D5: Conversion semantics — Point applies offset, Quantity does not

**Choice:** `Point.of(raw, unit)` computes `raw * siFactor + siOffset`. `Quantity.of(raw, unit)` computes `raw * siFactor` only.
**Alternatives:**
- Both apply offset (current behaviour) — mathematically incorrect for displacements. A temperature difference of 20°C = 20K, not 293.15K.
- Neither applies offset — loses affine conversion capability entirely
**Rationale:** This is the mathematical definition of the two spaces. Offset is the displacement between an affine origin and absolute zero. It applies to positions (Points) but not to displacements (Quantities). The current `Quantity.of()` applies offset — this is a latent bug surfaced by the Point/Quantity analysis.
**Trade-offs:** Breaking change to `Quantity.of()` for units with non-zero siOffset. All existing temporal units have siOffset = 0 so are unaffected. Temperature Quantity construction must be audited.
**Sources:** Mathematical definition of affine spaces; mp-units conversion model
**Exploration:** deep-analysis
**Status:** captured
