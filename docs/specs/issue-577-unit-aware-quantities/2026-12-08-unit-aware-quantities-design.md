# Unit-Aware Quantities — Design Spec

**Issue:** mvel/mvel#577
**Date:** 2026-12-08

## Summary

Add unit-aware quantities to MVEL3 expressions, enabling dimension-safe arithmetic
with compile-time checking and runtime coercion. Unifies numeric unit suffixes,
string-to-type coercion, and inline casts under the existing `#` operator.

### Relationship to issue #577 phasing

Issue #577 identified three phases:
- **Phase 1:** Temporal operators with long values (prove pluggable operator
  architecture handles temporal operators).
- **Phase 2:** Unit-suffixed literals (parse `5ms`, `8d` as typed quantities).
- **Phase 3:** Compile-time dimension checking.

This design **subsumes all three phases**. The pluggable operator architecture
(#505) is already implemented. The 4 blocked tests in `DrlCatchAllTest`
(`testTemporalAfterWithArgsInfinite`, `testTemporalAfterWithThreeArgsInfinite`,
`testTemporalAfterWithTemporalArgs`, `testInvalidTemporalArgs`) need temporal
literals resolved to `Quantity<Time>` values and passed to the `after` operator
SPI. Under this design:

```mvel
this after(5s, 10s) $a
```

Transpiles to (via #505 infix operator pipeline):

```java
Operators.after(this, $a, s("5"), s("10"))
```

Where `s("5")` returns `Quantity<Time>` and the `after` operator implementation
extracts the millisecond value. Phase 1's "plain long milliseconds" approach
is unnecessary — the quantity abstraction is cleaner and directly unblocks the
tests.

## Design Principles

1. **Compile-time = dimension compatibility.** `5m + 6pints` is a type error (Length + Volume).
   The compiler only needs to know the dimension, not the conversion factor.
2. **Runtime = conversion factors.** `5m + 6ft` is same-dimension arithmetic (Length + Length).
   The actual factor (1 ft = 0.3048 m) is a runtime concern.
3. **Standard Java mechanisms.** Units are Java classes. Aliases are static methods.
   Imports are `import` and `import static`. No custom registry API.
4. **Pluggable by design.** MVEL3 ships with minimal built-in units. Host applications
   (e.g. Drools) import their own unit packages.

## Migration from Hardcoded Temporal Literals

The existing `Mvel3Lexer.g4` has hardcoded temporal literal tokens:

```antlr
MILLISECOND_LITERAL : Digits 'ms';
SECOND_LITERAL      : Digits ('s' | 'sec');
MINUTE_LITERAL      : Digits ('m' | 'min');
HOUR_LITERAL        : Digits ('h' | 'hr');
DAY_LITERAL         : Digits 'day';
```

These are **removed** as part of this design. ANTLR's longest-match rule means
`5s` matches `SECOND_LITERAL` before `DECIMAL_LITERAL` + `IDENTIFIER` — the
two mechanisms are incompatible and cannot coexist.

### What is removed

1. **Lexer tokens:** `MILLISECOND_LITERAL`, `SECOND_LITERAL`, `MINUTE_LITERAL`,
   `HOUR_LITERAL`, `DAY_LITERAL` — all deleted from `Mvel3Lexer.g4`.
2. **Parser rules:** `temporalLiteral` and `temporalLiteralChunk` — deleted from
   `Mvel3Parser.g4`. The `literal` rule's `temporalLiteral` alternative is removed.
3. **AST nodes:** `TemporalLiteralExpr`, `TemporalLiteralChunkExpr`,
   `TemporalLiteralInfiniteChunkExpr`, `TemporalChunkExpr` — deleted from
   `mvel3-ast`. Their meta-models are also removed.
4. **Converter:** `LiteralConverter.buildTemporalLiteral()` and
   `buildTemporalLiteralChunk()` — removed.
5. **Rewriter:** The `"TemporalLiteralExpr"` case in `MVELToJavaRewriter.rewrite()`
   that transpiles `3h30m` → `Duration.ofHours(3).plusMinutes(30)` — removed.
6. **Printer:** The `TemporalLiteral*` visitor methods in `MVELPrintVisitor` — removed.

### Compound quantities

The existing grammar supports `temporalLiteral : temporalLiteralChunk+`, allowing
compound expressions like `3h30m` as a single multi-chunk literal. The new design
**preserves this syntax** and generalises it to all dimensions via a structural
lexer rule and a generic framework handler.

#### Lexer rule

A new `COMPOUND_QUANTITY` token matches the structural pattern of alternating
digits and letters, with two or more chunks:

```antlr
COMPOUND_QUANTITY : Digits Letter+ Digits Letter+ (Digits Letter+)* ;
```

This is purely structural — no domain knowledge. The lexer matches `3h30m`,
`5ft6in`, `2kg500g` as single tokens without knowing what the suffixes mean.
Single-unit expressions like `3h` do NOT match (only one chunk) and fall
through to `DECIMAL_LITERAL` + `IDENTIFIER` for the bare suffix rule.

#### Compound handler — first unit dictates

The first chunk's unit determines the handler for the entire compound
expression. The rewriter resolves the first suffix, finds its container
class, and delegates the full compound token to that handler.

1. Split the token into chunks: `"3h30m"` → `[("3","h"), ("30","m")]`
2. Resolve the **first** suffix (`h`) via imports → `TemporalUnits`
3. Delegate to `TemporalUnits`' compound handler with all chunks
4. The handler resolves subsequent suffixes, verifies same dimension,
   and produces the combined result

**Opt-in via marker interface.** Not all units support compound syntax.
The container class must implement `CompoundSupport<D>` to enable it:

```java
public interface CompoundSupport<D extends Dimension> {
    Quantity<D> compound(List<Pair<String, String>> chunks);
}

public class TemporalUnits implements CompoundSupport<Time> {
    @Override
    public Quantity<Time> compound(List<Pair<String, String>> chunks) {
        // resolve each suffix, verify temporal, sum
    }
}
```

If the first chunk's container class does NOT implement `CompoundSupport`,
the compiler emits an error: "unit 'kg' does not support compound
expressions — use `2kg + 500g` instead."

This lets each domain control its own compound logic. A default
implementation (resolve all, verify dimension, sum) is provided as a
base class. Domains can override — e.g. a temporal handler might produce
a `Duration` directly rather than going through `Quantity<Time>.add()`.

**Compile-time rewrite path.** Some units can be fully resolved at compile
time — values are literals, conversion factors are constants. The handler
declares this via an optional `compileTimeRewrite` method:

```java
public interface CompoundSupport<D extends Dimension> {
    Quantity<D> compound(List<Pair<String, String>> chunks);

    default Optional<Expression> compileTimeRewrite(
            List<Pair<String, String>> chunks) {
        return Optional.empty();
    }
}
```

Temporal units implement `compileTimeRewrite` to fold compound literals
to a constant `long` (milliseconds):

```mvel
this after(3h6m) $a
```

Transpiles to:

```java
AfterOperator.after(this, $a, 11160000L)
```

No `Quantity` object allocated at runtime — just a constant in the
bytecode. Units whose conversion requires runtime data (e.g. currency
exchange rates) return `Optional.empty()` and fall back to runtime
`Quantity` objects.

Dimension mismatch in any chunk → compile error: `3h30pints` fails
because `pints` (Volume) doesn't match the first chunk's dimension (Time).

Works for any domain:
```mvel
3h30min         // temporal: h("3").add(min("30"))
5ft6in          // length: ft("5").add(in("6"))
2kg500g         // mass: kg("2").add(g("500"))
```

#### AST node

```java
public class CompoundQuantityExpr extends Expression {
    private List<BareSuffixExpr> chunks;  // each chunk is a value+suffix pair
}
```

The rewriter lowers this to chained `.add()` calls after resolving each
chunk's suffix and verifying dimension consistency.

### Migration path

Existing MVEL3 expressions using temporal literals require minimal changes:

| Before | After |
|--------|-------|
| `5s` | `5s` (unchanged — now resolves via alias) |
| `3h30m` | `3h30m` (unchanged — now uses compound quantity) |
| `3h30m` | `3h30min` (also valid — `min` avoids `m` ambiguity) |
| `500ms` | `500ms` (unchanged) |

**No breaking changes for compound literals.** The compound quantity rule
preserves the existing CEP idiom while generalising it to all dimensions.

## Syntax — Three Forms

All three forms are equivalent and produce the same typed quantity:

```mvel
5s                      // bare suffix (shorthand)
5#s                     // numeric literal + hash tag
"5"#s                   // string literal + hash tag
```

### Bare suffix: `<numeric><identifier>`

Adjacency of a numeric literal and an identifier, with no operator between them.
The identifier resolves to a static method via `import static`.

```mvel
5s          // 5 seconds
100m        // 100 metres (requires LengthUnits.* import)
5pints      // 5 pints
3min        // 3 minutes (convention: 'min' not 'm' — avoids temporal/spatial ambiguity)
```

**Whitespace insensitivity.** ANTLR sends whitespace to the HIDDEN channel
before the parser sees tokens. The parser cannot distinguish `5s` (no space)
from `5 s` (with space) — both produce `DECIMAL_LITERAL("5") IDENTIFIER("s")`.
This is an intentional design choice, not an ambiguity:

- MVEL3 has **no implicit multiplication**. `5 m` has never meant `5 * m` —
  it was a syntax error before this design. The BareSuffix rule gives meaning
  to previously invalid syntax.
- If the identifier does not resolve to an imported unit alias, the compiler
  emits a semantic error (see §Error Handling).
- Users who want numeric-times-variable write `5 * m` with the explicit operator.

### Hash on numeric: `<numeric>#<identifier>`

The `#` operator qualifies a numeric literal with a unit tag. The tag resolves
via either `import` (type) or `import static` (method).

```mvel
5#days      // 5 days (bare 5days also works; hash form is equivalent)
5#s         // 5 seconds
5#Pints     // 5 pints (using imported type)
```

### Hash on string: `<string>#<identifier>`

The `#` operator qualifies a string literal, enabling non-numeric coercions
(ISO dates, ISO durations, formatted values).

```mvel
"2026-12-08"#IsoDate        // → LocalDate
"P5D"#Duration              // → Duration (ISO 8601)
"5"#Pints                   // → Quantity<Volume>
```

**Why not just `Duration.parse("P5D")`?** The hash-on-string form provides
value beyond standard Java method calls:

1. **Ergonomics.** `"2026-12-08"#IsoDate` is concise and natural in MVEL
   expressions embedded in DRL rules (often single-line constraints).
   `java.time.LocalDate.parse("2026-12-08")` requires a fully qualified
   name or separate import and is visually noisy.
2. **Pluggable coercion.** The hash form uses the coercion system. If a
   host application defines a custom `IsoDate` class with different
   parsing logic, it plugs in transparently — the coercion target is
   determined by what's imported, not hardcoded.
3. **Consistent syntax.** The hash form provides a uniform syntax for all
   type qualifications: numeric units (`5#s`), string coercions
   (`"P5D"#Duration`), and inline casts (`expr#Type#`). One syntax
   pattern for all conversions.
4. **Dimension registration (future).** When Points are implemented,
   `"2026-12-08"#IsoDate` could register the result as a Point in the
   Time dimension, enabling compile-time dimension checking on date
   arithmetic — making the form architecturally necessary, not just sugar.

### Trailing `#` rules

The existing `expression HASH typeType HASH` grammar survives for two cases:

- **Qualified type names:** `expr#org.foo.Type#` — trailing `#` required when
  the type contains dots (parser needs to know where the type ends).
- **Member access after cast:** `expr#Type#field` — trailing `#` separates the
  type from the subsequent member access.

Simple tags (no dots, no member access) never need a trailing `#`.

## Java Numeric Suffix Divergence

MVEL3 deliberately does not support Java's `d`/`f`/`l` numeric literal suffixes.
This reclaims those single letters for unit aliases.

| Letter | Java meaning (dropped) | Available for units | Alternative for Java semantics |
|--------|----------------------|--------------------|-----------------------------|
| `d`    | double literal       | days, etc.         | `5.0` or `(double) 5`      |
| `f`    | float literal        | Fahrenheit, etc.   | `(float) 5`                |
| `l`/`L`| long literal         | litres, etc.       | `(long) 5`                 |

**Prerequisite: lexer override.** The imported `JavaLexer.g4` currently defines
`DECIMAL_LITERAL` with `[lL]?` and `FLOAT_LITERAL` with `[fFdD]?`. These
suffixes must be removed before bare suffix syntax can work for `d`, `f`, or `l`.
`Mvel3Lexer.g4` overrides these rules (ANTLR's import mechanism allows the
importing grammar to redefine tokens from the imported grammar):

```antlr
// Override JavaLexer rules — remove d/f/l suffixes
DECIMAL_LITERAL : ('0' | [1-9] (Digits? | '_'+ Digits));
FLOAT_LITERAL   : (Digits '.' Digits? | '.' Digits) ExponentPart?
                | Digits ExponentPart;
```

**Backward compatibility:** Existing MVEL3 expressions using `5.0d` for explicit
doubles or `5L` for explicit longs will break. This is intentional — MVEL3 uses
`5.0` for doubles and `(long) 5` for longs. Java's numeric suffixes are not part
of MVEL3's design goals.

**Alias shadowing rule:** Registered aliases may shadow `d`/`f`/`l` (lexer
convenience) but may NEVER shadow Java keywords (`int`, `double`, `if`, `while`,
etc.). Keywords are structural grammar; numeric suffixes are not.

## Import Mechanism — Two-Tier Access

Units use standard Java import semantics. The import form determines which
syntax is available:

### Regular import — enables `#Type` form

```java
import org.mvel3.units.volume.Pints;
```

Enables: `"5"#Pints`, `5#Pints`
Does NOT enable: `5pints` (bare suffix)

The type provides compile-time dimension information via its type hierarchy
(e.g. `Pints implements UnitType<Volume>`).

### Static import — enables bare suffix and `#alias` form

```java
import static org.mvel3.units.VolumeUnits.pints;
import static org.mvel3.units.VolumeUnits.pt;
```

Enables: `5pints`, `5pt`, `5#pints`, `5#pt`, `"5"#pints`, `"5"#pt`

Wildcard: `import static org.mvel3.units.VolumeUnits.*` imports all aliases
for a dimension.

### Alias conflict resolution

If two static imports define the same alias name, the compiler reports a
**duplicate alias error** — identical to Java's behaviour for conflicting
static method imports.

```java
import static org.mvel3.units.TemporalUnits.*;   // defines m() for minutes
import static org.mvel3.units.LengthUnits.*;      // defines m() for metres
// ERROR: ambiguous alias 'm' — imported from both TemporalUnits and LengthUnits
```

### Aliased imports — `as` clause

MVEL3 supports aliased imports, following Kotlin and Groovy precedent.
Any import (regular or static) can be renamed at the import site:

```java
import static org.mvel3.units.TemporalUnits.m as min;  // rename m → min
import static org.mvel3.units.LengthUnits.m;            // m = metres (default)
```

This resolves the `m` collision (metres vs minutes vs months) without
requiring convention-based workarounds. The user controls the naming:

```java
import static org.mvel3.units.TemporalUnits.m as mo;    // m → months
import static org.mvel3.units.LengthUnits.m;             // m = metres
// 5m = 5 metres, 5mo = 5 months — no ambiguity
```

**Applies to all imports, not just units.** This is a general MVEL3
language feature with well-understood semantics (Kotlin, Groovy, Scala
all support it). The unit system is the motivating use case but the
feature is not unit-specific.

**Grammar extension:**

```antlr
importDeclaration
    : IMPORT STATIC? qualifiedName ('.' '*')? (AS identifier)? ';'
    ;
```

The `AS` keyword is contextual — it is only reserved in import position,
not a general keyword. This avoids breaking expressions that use `as` as
a variable name.

**Convention defaults.** Built-in temporal units still use unambiguous
default aliases to minimise the need for `as`:

| Unit | Default alias | Why |
|------|--------------|-----|
| minutes | `min` | Avoids `m` (metres) collision |
| months | `mo` | Avoids `m` (metres) collision |
| days | `d`, `days` | No common collision |
| hours | `h`, `hr` | No common collision |
| seconds | `s`, `sec` | No common collision |
| milliseconds | `ms` | No common collision |

The `as` clause is there when conventions aren't enough — the user
always has an escape hatch.

### Typical usage in Drools

```drl
import org.mvel3.units.temporal.*;                    // types: Seconds, Days, ...
import static org.mvel3.units.TemporalUnits.*;        // aliases: s, ms, min, h, days, ...
import static org.mvel3.units.VolumeUnits.*;           // aliases: pints, pt, l, ...

rule "Delayed Response"
when
    $a : Event()
    $b : Event(this after(5s, 10s) $a)
then
    ...
end
```

## Unit Type Model

### Dimension interface

```java
public interface Dimension {}

public interface Time extends Dimension {}
public interface Length extends Dimension {}
public interface Volume extends Dimension {}
public interface Mass extends Dimension {}
// ... extensible by host applications
```

### UnitType interface

```java
public interface UnitType<D extends Dimension> {
    BigDecimal siFactor();
}
```

The generic parameter `D` is the **single source of truth** for the
dimension. No `@Dimension` annotation — that would duplicate information
already carried by the type parameter and create a coherence risk (what
happens when `@Dimension(Mass.class)` is paired with `UnitType<Volume>`?).

The `siFactor()` method returns the conversion factor to SI base units
as `BigDecimal` for full precision consistency. The spec justifies `String`
input for user values to preserve exact decimal representation — the same
reasoning applies to conversion factors. Physical constants like
`0.000473176` (pints → cubic metres) must not be degraded by IEEE 754
double representation in the conversion pipeline.

This is a method, not an annotation (`@SIFactor`), because:
1. `Quantity` is designed as a record. Reading an annotation requires
   reflection; calling a method is a direct invocation.
2. Methods can be overridden for unit types with computed factors.
3. No annotation processing infrastructure is needed.

### Unit type class

Each unit is a class implementing `UnitType<D>`:

```java
public class Pints implements UnitType<Volume> {
    private static final BigDecimal FACTOR = new BigDecimal("0.000473176");
    @Override
    public BigDecimal siFactor() { return FACTOR; } // pints → cubic metres
}

public class Seconds implements UnitType<Time> {
    @Override
    public BigDecimal siFactor() { return BigDecimal.ONE; } // SI base unit
}
```

No annotations on the unit class itself. The dimension comes from the
generic parameter. The conversion factor comes from the `siFactor()` method.
Aliases are defined entirely on the alias methods (see below).

### Alias methods

Aliases are static methods on a per-dimension container class. The
`@AliasFor` annotation ties each method back to its unit type, enabling
the compiler to extract dimension information from the method's return
type (`Quantity<Volume>`) and unit metadata from the referenced class:

```java
public class VolumeUnits {
    @AliasFor(Pints.class)
    public static Quantity<Volume> pints(String v) {
        return Quantity.of(v, new Pints());
    }

    @AliasFor(Pints.class)
    public static Quantity<Volume> pt(String v) { return pints(v); }

    @AliasFor(Litres.class)
    public static Quantity<Volume> litres(String v) {
        return Quantity.of(v, new Litres());
    }

    @AliasFor(Litres.class)
    public static Quantity<Volume> l(String v) { return litres(v); }
}
```

**Single registration surface.** There is no `@Aliases` annotation on the
unit type class. The alias methods are the only mechanism — they are what
gets static-imported, what the rewriter resolves, and what the compiler
uses for dimension inference. Having a second `@Aliases` annotation on the
class would be dead metadata that could diverge from the actual methods.
This follows Design Principle #3: "Standard Java mechanisms."

### Why alias methods take `String`

The `String` parameter type is deliberate, not an omission:

1. **Uniform API.** All three syntax forms produce a string argument:
   `5pints` → `pints("5")`, `"5"#pints` → `pints("5")`,
   `"P5D"#Duration` → `Duration("P5D")`. One method signature handles all forms.
2. **Precision preservation.** Numeric quantities use `BigDecimal` internally.
   Passing `"0.1"` preserves exact decimal representation; passing `0.1` as
   `double` introduces IEEE 754 rounding (`0.1000000000000000055511151...`).
3. **Non-numeric coercion.** ISO date strings, duration strings, and other
   non-numeric formats are naturally strings — `"P5D"`, `"2026-12-08"`.

### `Quantity<D>` record API

```java
public record Quantity<D extends Dimension>(
    BigDecimal siValue,
    UnitType<D> unit
) {
    public static <D extends Dimension> Quantity<D> of(String value, UnitType<D> unit) {
        BigDecimal raw = new BigDecimal(value);
        BigDecimal si = raw.multiply(unit.siFactor());
        return new Quantity<>(si, unit);
    }

    public Quantity<D> add(Quantity<D> other) {
        return new Quantity<>(siValue.add(other.siValue), unit);
    }

    public Quantity<D> subtract(Quantity<D> other) {
        return new Quantity<>(siValue.subtract(other.siValue), unit);
    }

    public Quantity<D> multiply(BigDecimal scalar) {
        return new Quantity<>(siValue.multiply(scalar), unit);
    }

    public Quantity<D> divide(BigDecimal scalar) {
        return new Quantity<>(siValue.divide(scalar, MathContext.DECIMAL128), unit);
    }

    /** Convert from SI base to the given target unit. */
    public BigDecimal in(UnitType<D> targetUnit) {
        return siValue.divide(targetUnit.siFactor(), MathContext.DECIMAL128);
    }
}
```

**No `toMillis()` on `Quantity<D>`.** A temporal convenience method on
generic `Quantity<D>` would be callable on any dimension (`fivePints.toMillis()`
compiles but is meaningless). This violates the type safety that the design
is built around. Instead, `TemporalUnits` provides a type-safe static method:

```java
public class TemporalUnits {
    private static final BigDecimal MILLIS_PER_SECOND = new BigDecimal("1000");

    public static long toMillis(Quantity<Time> q) {
        return q.siValue().multiply(MILLIS_PER_SECOND).longValue();
    }
    // ... alias methods ...
}
```

This is callable only on `Quantity<Time>` — the compiler rejects
`TemporalUnits.toMillis(fivePints)` at compile time.

**Result unit semantics.** After `5pints + 3litres`, the result stores the
SI base value (cubic metres) and remembers the left operand's unit. To
display in a specific unit, call `.in(targetUnit)`:
`result.in(new Pints())` → `11.35...`.

Designed as a `record` now so it can become a `value record` when Valhalla
ships (JDK 28, JEP 401) — zero heap allocation, no pointer indirection.

### Compile-time dimension checking

The compiler checks dimension compatibility via generic return types:

- `Quantity<Volume> + Quantity<Volume>` → OK
- `Quantity<Volume> + Quantity<Length>` → compile error

JDK types like `java.time.Duration` cannot implement `Quantity<Time>` (they
are sealed JDK classes). Interoperability with `Duration` is handled via
explicit conversion: `TemporalUnits.toDuration(Quantity<Time>)` /
`TemporalUnits.toMillis(Quantity<Time>)`. The `Quantity<Time>` type is
MVEL3's temporal quantity — `Duration` is not directly assignable to it.

### Runtime conversion

Within the same dimension, different units are converted to SI base for arithmetic:

```
5pints + 3litres
→ pints("5") + litres("3")
→ Quantity<Volume>(0.002365882) + Quantity<Volume>(0.003)
→ Quantity<Volume>(0.005365882)
```

The conversion factor comes from `UnitType.siFactor()` (returning `BigDecimal`)
on the unit type class. The `Quantity.of(String, UnitType)` factory multiplies
the raw value by the SI factor at construction time — both operands are
`BigDecimal`, so the entire pipeline is free of IEEE 754 precision loss.

### Conversion factor scope

The `siFactor()` method works for units with fixed conversion factors
(length, mass, volume, most temporal units). Returning `BigDecimal` ensures
the entire conversion pipeline — from user input (`String`) through factor
multiplication (`BigDecimal`) to SI base value (`BigDecimal`) — operates
without IEEE 754 precision loss.

Dynamic factors (e.g., currency exchange rates) are out of scope. Domains
requiring dynamic conversion should implement their own `Quantity` subtype
with a runtime factor lookup.

## Points vs Quantities (Future Work)

The type system could distinguish between quantities (amounts) and points
(positions). This is **out of scope for the initial implementation** but
documented here for design continuity.

| Operation | Example | Result |
|-----------|---------|--------|
| quantity + quantity | `5s + 3s` | quantity (`8s`) |
| point - point | `date2 - date1` | quantity (duration) |
| point + quantity | `date + 5days` | point (new date) |
| point + point | `date1 + date2` | **compile error** |

Implementing point arithmetic requires:
1. A `Point<D>` marker type or adapter mechanism for JDK types (`LocalDate`,
   `Instant`) that cannot implement custom interfaces.
2. Compiler rules for point/quantity operator return types.
3. Transpilation for point operations (e.g., `date + 5days` →
   `date.plusDays(5)`).

Tracked in #603.

## Transpilation

All three syntax forms are desugared in the `MVELToJavaRewriter`, which
already handles `BigDecimalLiteralExpr`, `BigIntegerLiteralExpr`, and
`TemporalLiteralExpr` → Java method call transformations. The new quantity
forms follow the same pattern.

### Bare suffix

```mvel
5s + 3ms
```

Transpiles to:

```java
s("5").add(ms("3"))
```

Where `s` and `ms` are static-imported methods returning `Quantity<Time>`.
The `+` operator is rewritten to `.add()` by the rewriter (same mechanism
as BigDecimal operator overloading).

### Hash on numeric

```mvel
5#s
5#Pints
```

When the tag resolves to a **static-imported alias method**, transpiles
identically to bare suffix:

```java
s("5")                          // alias method via import static
```

When the tag resolves to a **regular-imported type** (e.g., `Pints`),
transpiles to a `Quantity.of()` factory call:

```java
Quantity.of("5", new Pints())   // type import via regular import
```

The `Quantity.of(String, UnitType<D>)` factory converts the value to SI
base using the unit's `siFactor()` and returns `Quantity<Volume>`.

### Hash on string — alias import

```mvel
"P5D"#duration
```

When the tag resolves to a **static-imported alias method**:

```java
duration("P5D")
```

The alias method handles parsing internally (e.g., `Duration.parse("P5D")`).

### Hash on string — type import

```mvel
"2026-12-08"#IsoDate
```

When the tag resolves to a **regular-imported type**, there are two cases:

**Unit type** (implements `UnitType<D>`): transpiles to `Quantity.of()`:

```java
// "5"#Pints where Pints implements UnitType<Volume>
Quantity.of("5", new Pints())
```

**Non-unit type** (coercion target): the transpiler resolves a factory
method on the target type using Java-idiomatic conventions, tried in order:

1. `parse(String)` or `parse(CharSequence)` — matches `java.time.*` types
   (`LocalDate.parse(...)`, `Duration.parse(...)`)
2. `valueOf(String)` — matches Java wrapper types (`Integer.valueOf(...)`)
3. Single-argument `String` constructor — fallback

```java
// "2026-12-08"#LocalDate → resolves parse(CharSequence)
LocalDate.parse("2026-12-08")

// "5"#Integer → resolves valueOf(String)
Integer.valueOf("5")

// "hello"#CustomType → resolves String constructor
new CustomType("hello")
```

The resolution uses JavaParser's type solver to inspect the target type's
declared methods at compile time. If none of the three patterns match,
the compiler emits an error: "type 'X' has no String coercion method."

This is a **new coercion path**, independent of `CoerceRewriter`.
`CoerceRewriter` handles compiler-inferred coercions (e.g., `int` → `BigDecimal`
when the target type is known from context). The hash-on-string form is a
user-directed coercion where the user explicitly names the target type —
the transpiler resolves the factory method directly, without going through
the coercion registry.

### Temporal operator arguments

```mvel
this after(5s, 10s) $a
```

Transpiles via the #505 infix operator pipeline:

```java
AfterOperator.after(this, $a, s("5"), s("10"))
```

Where `s("5")` returns `Quantity<Time>`. The `after` operator accepts
`Quantity<Time>` directly — no coercion layer is needed:

```java
@InfixOperator("after")
public class AfterOperator {
    public static boolean after(@Left long thisTime, @Right long otherTime,
                                @Arg Quantity<Time> minDelay,
                                @Arg Quantity<Time> maxDelay) {
        long diff = thisTime - otherTime;
        return diff >= TemporalUnits.toMillis(minDelay)
            && diff <= TemporalUnits.toMillis(maxDelay);
    }
}
```

**Why the operator accepts `Quantity<Time>`, not `Long`.**

The alternative — having the operator accept `Long` and using `CoerceRewriter`
to auto-coerce `Quantity<Time>` → `Long` — has two structural problems:

1. **Fragile key matching.** `CoerceRewriter` looks up coercions via
   `ResolvedType.describe()`, which returns the full parameterized type
   string (e.g., `org.mvel3.units.Quantity<org.mvel3.units.Time>`). A
   coercion key must match this exact string — brittle and dependent on
   JavaParser's `describe()` format.

2. **Wrong abstraction level.** The `after` operator IS temporal. Its
   method signature should express that by accepting `Quantity<Time>`,
   enforcing dimension safety at compile time. Hiding the dimension
   behind a `Long` parameter and relying on a coercion bridge moves
   type safety from the compiler to a runtime string-matching table.

This unblocks all 4 disabled tests in `DrlCatchAllTest`. The operator
signature enforces that only temporal quantities can be passed — the
compiler rejects `this after(5pints, 10litres) $a` at compile time
because `Quantity<Volume>` is not assignable to `Quantity<Time>`.

## Lexer Changes

1. **Remove hardcoded temporal literal tokens.** Delete `MILLISECOND_LITERAL`,
   `SECOND_LITERAL`, `MINUTE_LITERAL`, `HOUR_LITERAL`, `DAY_LITERAL` from
   `Mvel3Lexer.g4`. After removal, `5s` lexes as `DECIMAL_LITERAL` `IDENTIFIER`
   — exactly what the bare suffix grammar rule expects.

2. **Override `d`/`f`/`l` numeric suffix rules.** Add overrides in `Mvel3Lexer.g4`
   for `DECIMAL_LITERAL` and `FLOAT_LITERAL` that strip the `[lL]?` and `[fFdD]?`
   suffixes from the imported `JavaLexer.g4` rules (see §Java Numeric Suffix
   Divergence for the concrete override rules).

3. **`HASH` token already exists** in `Mvel3Lexer.g4` as `HASH : '#'`.

## Parser Changes

### Concrete ANTLR grammar rules

Add two new expression alternatives in `Mvel3Parser.g4`:

```antlr
expression
    // Base (non-left-recursive) alternatives:

    // NEW: Bare suffix — numeric literal immediately followed by identifier
    // Must be listed BEFORE PrimaryExpression so ANTLR4 prediction selects
    // it when DECIMAL_LITERAL/FLOAT_LITERAL is followed by IDENTIFIER.
    // BigDecimalLiteral and BigIntegerLiteral are excluded: their lexer
    // tokens include a trailing B/b or I/i suffix that would be passed
    // as part of the numeric string (e.g., "5B") causing BigDecimal
    // parse failure. Users wanting BigDecimal precision get it via the
    // String parameter — s("5") already uses new BigDecimal("5").
    | (DECIMAL_LITERAL | FLOAT_LITERAL) identifier                  #BareSuffixExpression

    | primary                                                       #PrimaryExpression
    // ... existing list/map literal rules ...

    // Left-recursive alternatives:

    // NEW: Hash tag — expression#identifier (no trailing #)
    | expression HASH identifier                                    #HashTagExpression

    // EXISTING: Fully qualified inline cast — requires trailing #
    | expression HASH typeType HASH
      (identifier arguments? | '[' expression ']')?                 #InlineCastExpression

    // ... rest of expression alternatives ...
    ;
```

**Bare suffix parsing.** The BareSuffixExpression rule uses raw lexer tokens
(`DECIMAL_LITERAL`, `FLOAT_LITERAL`) rather than the `literal` parser rule
to avoid ambiguity with `PrimaryExpression`. `BigDecimalLiteral` and
`BigIntegerLiteral` are excluded because their tokens include a trailing
suffix character (`B`/`b` or `I`/`i`) that would appear in the numeric
string passed to the alias method (e.g., `5Bs` → `s("5B")` →
`new BigDecimal("5B")` → `NumberFormatException`). BigDecimal precision is
already preserved via the `String` parameter — `s("5")` constructs
`new BigDecimal("5")` internally. After removing the temporal literal
tokens, `5s` lexes as `DECIMAL_LITERAL("5") IDENTIFIER("s")`. ANTLR4's
prediction algorithm resolves the overlap with PrimaryExpression by order:
BareSuffix is tried first; if the next token after the numeric literal is not
an identifier (e.g., `+`, `,`, `)`), it fails and falls through to
PrimaryExpression.

For `5 + s`: `DECIMAL_LITERAL("5") ADD("+")` — the `+` is not an `identifier`,
so BareSuffix fails; `5` matches via PrimaryExpression; `+ s` continues as
a binary operator expression. No ambiguity.

### Disambiguation: HashTagExpression vs InlineCastExpression

Both left-recursive alternatives start with `expression HASH`. ANTLR4's ALL(*)
prediction distinguishes them by lookahead past the identifier/type:

- Input `expr#tag` → after `HASH tag`, next token is NOT `HASH` → `HashTagExpression`
- Input `expr#Type#field` → after `HASH Type`, next token IS `HASH` → `InlineCastExpression`

No semantic predicate is needed — the structural difference (trailing `#`)
is sufficient for the parser.

### AST nodes

Two new AST nodes in `mvel3-ast` (`org.mvel3.parser.ast.expr`):

**`BareSuffixExpr`** — for `5s`, `100m`:

```java
public class BareSuffixExpr extends Expression {
    private Expression numericLiteral; // IntegerLiteralExpr or DoubleLiteralExpr
    private SimpleName unitName;       // "s", "m", "pints"
}
```

**`HashTagExpr`** — for `5#s`, `"5"#Pints`, `"P5D"#Duration`:

```java
public class HashTagExpr extends Expression {
    private Expression expression;     // numeric or string literal
    private SimpleName tag;            // "s", "Pints", "Duration"
}
```

**Lowering phase: MVELToJavaRewriter (not visitor).** Both nodes survive
through the visitor phase unchanged — the visitor creates them from the
ANTLR4 parse tree but does not resolve the unit identifier. Resolution
happens in the rewriter, which has access to the type solver and import
context. This is consistent with the existing pattern: `InlineCastExpr`
survives the visitor and is lowered in `processInlineCastExpr`.

The rewriter resolves the tag/unitName:
1. **Static-imported method** (e.g., `s`, `pints`): Replace node with
   `MethodCallExpr` — `s("5")`, `pints("100")`.
2. **Regular-imported type** (e.g., `Pints`, `IsoDate`): Replace node
   with coercion via `CoerceRewriter` — same path as `processInlineCastExpr`.
3. **Neither**: Semantic error — "Unknown unit or type 'xyz'."

This preserves dimension information through the AST until semantic
resolution. The type checker can inspect `HashTagExpr.tag` and
`BareSuffixExpr.unitName` to determine the dimension (via `@AliasFor`
on the resolved method → `UnitType<D>` → dimension `D`) before lowering.

**Existing nodes unchanged.** `InlineCastExpr` and
`FullyQualifiedInlineCastExpr` continue to handle the `expr#Type#` and
`expr#org.foo.Type#` forms (trailing `#`). The existing TODOs in
`FullyQualifiedInlineCastExpr` (generics support) and `processInlineCastExpr`
(non-reference types) are pre-existing issues unrelated to the unit design —
they will be tracked as separate issues.

### Removal of temporal parser rules

Delete from `Mvel3Parser.g4`:

```antlr
// REMOVED:
temporalLiteral
    : temporalLiteralChunk+
    ;

temporalLiteralChunk
    : MILLISECOND_LITERAL
    | SECOND_LITERAL
    | MINUTE_LITERAL
    | HOUR_LITERAL
    | DAY_LITERAL
    ;
```

Remove the `temporalLiteral` alternative from the `literal` rule.

## Java Evolution — Collision Assessment

No collision risk identified (researched 2026-12-08):

- **User-defined literal suffixes:** No JEP exists or is planned. MVEL3's bare
  suffix design occupies unclaimed design space.
- **String templates:** JEP 430/459/465 withdrawn in JDK 23, no successor.
  `"string"#Tag` does not collide with any Java proposal.
- **Value classes (Valhalla):** JEP 401 ships in JDK 28 (March 2027). `value record`
  enables zero-overhead quantity types. **Design `Quantity` as a record now** so it
  can become a `value record` later — no heap allocation, no pointer indirection.
- **Checker Framework:** Annotation-based unit qualifiers (`@m`, `@kg`) remain
  third-party only. Not in tension — operates at Java type level, not expression
  level. Potential integration point: MVEL3 could read Checker Framework annotations
  on fact properties to infer dimensions without rule-author annotation.

## Error Handling

### Unresolved unit identifiers

When a bare suffix or hash tag identifier cannot be resolved to an imported
unit alias or type, the compiler emits a diagnostic at the MVEL compile stage
(before transpilation to Java):

```
error: unknown unit suffix 'pints' — add 'import static org.mvel3.units.VolumeUnits.pints'
       or 'import static org.mvel3.units.VolumeUnits.*'
  5pints
   ^^^^^
```

The error fires during the rewriter's tag resolution phase (§Parser Changes,
"Lowering phase"). The diagnostic names the unresolved identifier and suggests
the import form.

### Dimension mismatch

Cross-dimension arithmetic produces a compile error:

```
error: dimension mismatch — cannot add Quantity<Length> to Quantity<Volume>
  5m + 3pints
     ^
```

### Invalid temporal arguments

The existing blocked test `testInvalidTemporalArgs` (`this after(5ms, 8f) $a`)
should produce a compile error when `f` is not an imported unit alias. If
`f` resolves to a non-temporal unit (e.g., Fahrenheit via `TemperatureUnits.*`),
the type mismatch is caught at compile time — `Quantity<Temperature>` is not
assignable to the operator's `@Arg Quantity<Time>` parameter:

```
error: type mismatch — Quantity<Temperature> cannot be assigned to Quantity<Time>
  this after(5ms, 8f) $a
                  ^^
```

## Resolved Design Decisions

1. **Derived dimensions: out of scope.** `5m / 2s` where the operands are
   different dimensions produces a **compile error** in the initial
   implementation. Derived dimension algebra (velocity = length/time) requires
   a type-level algebra that is substantial to design and implement correctly.
   Tracked in #602.

2. **Quantity class location: `mvel3-core`.** `Quantity<D>`, `Dimension`,
   `UnitType<D>`, and the `@AliasFor` annotation live in `mvel3-core`.
   Built-in unit classes (`TemporalUnits`, `Seconds`, etc.) also live in
   `mvel3-core`. A separate `mvel3-units` module adds complexity without
   benefit at this stage — it can be extracted later if the unit library
   grows.

3. **Built-in units: temporal units ship with MVEL3.** MVEL3 provides
   `TemporalUnits` with aliases `s`, `sec`, `ms`, `min`, `h`, `hr`, `days`
   out of the box. This directly unblocks the `DrlCatchAllTest` temporal
   operator tests. Host applications (Drools) can import additional units
   for their domains.

4. **Affine conversions (temperature): out of scope.** The `siFactor()`
   method (returning `BigDecimal`) supports multiplicative conversions only.
   All units in the initial scope (time, length, volume, mass) are
   multiplicative. Temperature and other affine conversions (K = C + 273.15)
   require an extended conversion model. Tracked in #601.

5. **Points vs Quantities: out of scope.** Point arithmetic (positions like
   `LocalDate`, `Instant`) requires a separate type mechanism for the compiler
   to recognise point types. The initial implementation only handles `Quantity`
   types. Tracked in #603.

## Comparison to Other Languages

| Aspect | F# | Manifold | Kotlin | MVEL3 |
|--------|-----|----------|--------|-------|
| Syntax | `5.0<m>` | `100 mph` | `5.seconds` | `5s`, `5#s`, `"5"#s` |
| Import | `open` module | Auto-discover | Regular imports | `import` + `import static` |
| Compile-time | Full (Abelian solver) | Full (operator types) | Per-domain | Full (generic types) |
| Runtime cost | Zero (erased) | Objects retained | Near-zero | Record objects (value record planned via Valhalla JDK 28) |
| String coercion | No | Date binding chains | No | **Yes (`"P5D"#Duration`)** |
| Language change | Yes (built-in) | Yes (compiler plugin) | No (library) | Lexer only |
