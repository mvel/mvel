---
layout: post
title: "Designing Units for MVEL3 — What F#, Manifold, and Kotlin Taught Us"
date: 2026-12-08
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [language-design, units, type-system, mvel3]
---

# Designing Units for MVEL3 — What F#, Manifold, and Kotlin Taught Us

MVEL3 needs unit-aware quantities. The immediate driver is temporal operators in Drools — `this after(5s, 10s) $a` — but the design question is bigger: how should a Java-compatible expression language handle `5s`, `5metres`, `"P5D"`, and `"2026-12-08"` in a way that's dimension-safe at compile time and extensible at runtime?

I spent a day researching what other languages did, then designing MVEL3's approach from scratch. The result is different from all of them, and I think it's better for our use case. Here's the reasoning.

## The landscape

Every language that tackles units lands somewhere on two axes: how deep the syntax goes (language-level vs library) and how much checking happens at compile time vs runtime.

![Unit syntax approaches across languages](images/unit-syntax-spectrum.svg)

**F#** is the gold standard for compile-time safety. Units are a first-class language feature — `5.0<m/s>` — with an Abelian group solver that tracks derived dimensions through arithmetic. Units are erased at runtime, so there's zero overhead. The catch: it's baked into the language. You can't bolt this onto Java.

**Manifold** is the closest analogue to what MVEL3 does. It's a javac compiler plugin that adds "binding expressions" — `100 mph` works via adjacency, resolved through `postfixBind()` methods. Full compile-time checking. But it requires a compiler plugin, which means it's not portable Java.

**Kotlin** uses extension properties: `5.seconds`. The dot avoids all lexer conflicts — `5.seconds` is unambiguously a property access on a numeric literal, never a suffix. I suspect this is exactly why they chose the dot form: `5s` would collide with Java's numeric literal suffixes (more on that shortly). The limitation is that there's no general dimensional framework — it's per-domain types only.

**Groovy** takes a similar dot approach: `5.meters`. Mostly runtime checking via JSR 385 underneath. `@CompileStatic` helps, but the safety is partial.

## The `#` operator — one syntax for everything

MVEL3 already had the `#` operator for inline casts: `expr#Type#field`. I'd been using it for type-qualified member access in Drools pattern constraints. The question was whether this same operator could handle units.

It can. The design unifies three concerns under one syntax:

```mvel
5s                      // bare suffix — numeric + identifier
5#s                     // hash on numeric
"5"#s                   // hash on string
"2026-12-08"#IsoDate    // string coercion — dates, durations
"P5D"#Duration          // ISO 8601 duration
```

![The # operator unification](images/hash-operator-unification.svg)

All three forms resolve through the same import mechanism and produce the same typed result. The `#` syntax is genuinely novel — no other language I found has explicit string-to-type coercion syntax. F# erases at runtime, so there's nothing to coerce. Manifold uses binding chains for dates. Kotlin and Groovy just don't address the string case.

The string form matters because ISO dates and durations are inherently strings. `"P5D"` can't be a numeric literal. The alternative — `Duration.parse("P5D")` — works but is verbose in a DRL constraint where you're writing single-line expressions. `"P5D"#Duration` is concise, explicit about the target type, and pluggable — a host application can register its own coercion targets.

## The d/f/l question — why `5.seconds` uses a dot

Here's a problem I'd been aware of but hadn't fully confronted: Java's numeric literal suffixes. `5d` is a double literal. `5f` is a float. `42L` is a long. If `5d` means "5 days" in your unit system, you've broken standard Java.

Kotlin and Groovy both sidestep this by using the dot: `5.seconds`, `5.meters`. The dot makes it a property/method access, cleanly separated from the literal. No lexer conflict possible.

I initially tried a different approach — reclaim `d`/`f`/`l` from Java entirely. MVEL3 isn't Java; it's a Java-compatible expression language with its own extensions. The reasoning was: `5.0` already means double, `(long) 5` replaces `5L`, and `(float) 5` replaces `5f`. The daily utility of `5d` for "5 days" in Drools rules outweighs the rare need for Java's numeric suffixes.

This broke 42 existing tests. Expressions like `42L` and `3.14f` are standard Java, and MVEL3 parses standard Java. Breaking them wasn't acceptable.

The fix is shadowing via imports. The lexer keeps standard Java behaviour — `5d` is a double literal, `42L` is a long literal, exactly as Java specifies. But when a unit alias `d` is imported (via `import static TemporalUnits.d`), the rewriter detects that the suffix matches an imported alias and reinterprets the literal as a unit expression. No import, no shadow. The user opts in explicitly.

Since Java provides other ways to get a double (`5.0`) or a long (`(long) 5`), losing access to those suffixes when you've imported units that shadow them is the lesser of evils. The alternative — requiring `5#d` every time you mean days — adds friction to the most common use case in Drools temporal operators.

## Import-based design — no registry API

One decision I'm particularly pleased with: units are just static methods. No custom registry API, no annotation processor, no service loader.

```java
public class TemporalUnits {
    @AliasFor(Seconds.class)
    public static Quantity<Time> s(String v) { return Quantity.of(v, new Seconds()); }

    @AliasFor(Seconds.class)
    public static Quantity<Time> sec(String v) { return s(v); }

    public static long toMillis(Quantity<Time> q) {
        return q.siValue().multiply(new BigDecimal("1000")).longValue();
    }

    public static Duration toDuration(Quantity<Time> q) {
        return Duration.ofMillis(toMillis(q));
    }
}
```

You import units the way you import any static method:

```java
import static org.mvel3.units.TemporalUnits.*;
```

The two-tier import system follows naturally from Java's existing conventions:

- `import org.mvel3.units.temporal.Seconds` — regular import, enables `"5"#Seconds` (type form)
- `import static org.mvel3.units.TemporalUnits.*` — static import, enables `5s`, `5sec` (bare suffix and alias form)

Aliased imports — `import static TemporalUnits.m as min` — resolve the `m`-for-metres vs `m`-for-minutes collision. Kotlin and Groovy both support `import ... as ...`; Java doesn't. MVEL3 adopts it. Standard practice on the JVM, nothing alien about it.

## Compound quantities — `3h30m`

CEP rules use compound temporal literals constantly: `3h30m`, `1min5s`. This syntax exists in MVEL3 today via hardcoded lexer tokens. Removing it would break the idiom.

The design preserves compound syntax through a structural lexer rule — `COMPOUND_QUANTITY : Digits Letter+ Digits Letter+ (Digits Letter+)*` — that matches any alternating digits-letters pattern. No temporal knowledge in the lexer. The first unit's container class provides the compound handler, and the framework does the rest: split into chunks, resolve each suffix, verify same dimension, sum.

This generalises beyond temporal: `5ft6in`, `2kg500g` — any units sharing a dimension get compound syntax for free.

The compound handler is opt-in via a `CompoundSupport<D>` interface on the container class. Not all units should support compound form — `3kg500usd` is a dimension mismatch, not a compound quantity.

For temporal literals, the compound handler can also fold to a constant at compile time: `3h6m` becomes `11160000L` (milliseconds) in the generated bytecode. No `Quantity` object allocated at runtime. Units with dynamic conversion factors (currency, for instance) fall back to runtime objects.

## The compile-time / runtime split

Every successful implementation lands on the same boundary: **compile-time checking for dimension compatibility, runtime computation for conversion factors**.

The compiler only needs to know that `metres` and `feet` are both `Length`. `Length + Volume` is a type error. The actual conversion factor (1 foot = 0.3048 metres) is a runtime concern — a `BigDecimal` returned by `UnitType.siFactor()`.

The `Quantity<D>` record carries the SI base value and the unit metadata. Arithmetic stays in `BigDecimal` throughout — no IEEE 754 precision loss in the conversion pipeline. We designed it as a record so it can become a `value record` when Project Valhalla ships in JDK 28, giving zero-overhead quantities with no heap allocation.

## What we didn't do

Three things are explicitly out of scope for the initial implementation:

**Derived dimensions.** `5m / 2s` producing `Quantity<Velocity>` where `Velocity = Length/Time` requires a type-level algebra. F# solves this with an Abelian group solver. We don't need it yet — the blocked tests are all single-dimension temporal quantities.

**Points vs quantities.** `LocalDate` is a point on the time scale, not an amount of time. Points have different arithmetic rules (point - point = quantity, point + quantity = point, point + point = error). This needs an adapter mechanism for JDK types that can't implement our interfaces.

**Affine conversions.** Temperature (Celsius to Fahrenheit requires offset + scale, not just multiplication). The `siFactor()` method works for all units in our initial scope. Temperature and other affine units need an extended conversion model.

Each is tracked as its own issue. The design accommodates them — the `Quantity<D>` generic parameter, the `UnitType<D>` interface, the import mechanism — nothing needs to change architecturally. They're extensions, not redesigns.

## Where this sits

MVEL3's unit system is closest to Manifold in power — full compile-time dimension checking, extensible units, natural syntax — but grounded in standard Java mechanisms rather than a compiler plugin. The unique contribution is the `#` operator for string-to-type coercion, which covers a gap none of the others address: ISO dates, ISO durations, and formatted values as first-class typed expressions.

The lexer change is minimal (remove hardcoded temporal tokens, add one structural rule for compounds). Everything else is standard Java: interfaces, generics, records, static methods, imports.

The implementation is now complete. `BareSuffixExpr` and `HashTagExpr` AST nodes, ANTLR4 parser rules, rewriter lowering to static method calls, and an integration test proving the full pipeline — parse, transpile, compile, execute — with temporal operator args. The 4 blocked tests that started this work are unblocked. The deferred items (d/f/l suffix shadowing, derived dimensions, affine conversions, points vs quantities) each have their own issue.
