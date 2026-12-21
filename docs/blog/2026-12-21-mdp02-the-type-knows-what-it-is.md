---
layout: post
title: "The Type Knows What It Is"
date: 2026-12-21
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [shadow, scalar, performance, type-system, methodhandle]
series: issue-670-double-scalar-shadow-storage
---

# The Type Knows What It Is

The original issue was narrow: use `double[]` instead of `Object[]` for shadow
storage when the imperfect dimension is a single-double record like
`CertaintyFactor(double cf)`. Memory footprint drops ~3x, cache lines stay
hot. A storage optimization.

That framing lasted about ten minutes into brainstorming.

The real insight was that "this Java record wraps a single primitive" is a
type-system fact, not a storage concern. `CertaintyFactor` is a typed double.
`Probability` is a typed double. Any future `IntCount(int value)` is a typed
long. The pattern recurs, and three places in MVEL were rediscovering it
independently at runtime — shadow storage boxing into `Object[][]`,
`ArithmeticOps.intCompare` doing reflective `getMethod("toCrisp").invoke()`
on every comparison, and the transpiler's `OverloadRewriter` scanning for a
`toCrisp()` method by name.

So we built `ScalarTypeInfo` — a descriptor that captures the fact once and
caches it forever. It detects single-primitive records, classifies them into
three lanes (DOUBLE, LONG, BOOLEAN), and provides extract/reconstruct
MethodHandles. The widening rules are simple: `float` promotes losslessly to
the DOUBLE lane, `int`/`short`/`byte`/`char` promote to the LONG lane,
`boolean` stands alone.

![ScalarTypeInfo and its three consumers](images/scalar-type-info-consumers.svg)

Three consumers, same descriptor.

**Shadow storage** was the catalyst. `Shadow` became an interface with two
implementations — `SingleDimShadow` for the common single-dimension case
(flat `double[]`, no outer array indirection) and `MultiDimShadow` for
the rare multi-dimension case. This keeps the dispatch bimorphic: two
implementations, two-entry inline cache, JIT handles it cleanly.
`BitSet` tracks which cells are set, because primitives can't represent
absence — `0.0` is a valid certainty factor, not a sentinel for "never
assessed."

**ArithmeticOps** was the worst offender. Every time the interpreter compared
a `CertaintyFactor` against a number, it ran `left.getClass().getMethod("toCrisp").invoke(left)` — reflective method lookup and invocation on every single
comparison. With `ScalarTypeInfo.of(left.getClass())`, the MethodHandle is
cached from the first call. Subsequent comparisons go through
`info.extractDouble(left)` — a direct MethodHandle invocation with no
reflection, no access checks, no argument boxing.

**The transpiler** already knew the type at compile time, but it was
generating `left.toCrisp()` — a convention-method call that relies on the
type implementing the right method with the right name. With `ScalarTypeInfo`,
the transpiler emits the actual record accessor: `left.cf()` for
CertaintyFactor, `left.value()` for Probability. No convention lookup needed —
the type knows what it is. For shadow comparisons, the transpiler now emits
`shadow.isSet(0, 0) && shadow.getScalarDouble(0, 0) > 0.5` instead of
`((CertaintyFactor) shadow.get(0, 0)).toCrisp() > 0.5`. The `isSet()` guard
means unset shadow properties evaluate to `false` in comparisons rather than
throwing — the correct semantic for "property never assessed."

The interesting design question was whether to use one or two Shadow
implementations. A single class with an internal `if (dimensionCount == 1)`
branch on every access is simpler but adds a branch to the hot path.
Two classes means bimorphic dispatch, which the JIT handles with a two-entry
inline cache. Three or more would hit megamorphic dispatch and deoptimise.
Staying at exactly two is the sweet spot — the transpiler generates calls
against the concrete type directly, so compiled mode gets no virtual dispatch
at all.

One thing I didn't anticipate: the MethodHandle lookup in `ScalarTypeInfo`
initially used `MethodHandles.privateLookupIn()`, which requires the calling
module to have access to the target type's package. That breaks in modular
JVM deployments where user-defined record types live in strongly encapsulated
modules. The fix was to prefer `publicLookup()` and fall back to
`privateLookupIn()` only for non-public types. Public records — which is what
production imperfect types will be — work without any module opens directives.

The three-lane model (DOUBLE, LONG, BOOLEAN) is deliberate overspecification
for where we are today — every existing imperfect type is DOUBLE. But the cost
of adding the lanes now is near zero (an enum and two branches in the
widening methods), and it means `ScalarTypeInfo` is immediately reusable when
the JSON (#677) and YAML (#678) backing stores arrive. Those stores will have
the same "I know this field is really a double, don't box it" problem, and the
descriptor is already waiting.
