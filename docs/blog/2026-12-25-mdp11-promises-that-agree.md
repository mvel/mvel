---
layout: post
title: "Promises That Agree"
date: 2026-12-25
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [trait-system, transpiler, testing, alignment]
---

# Promises That Agree

Four bugs, one pattern: two parts of the system making promises about the same thing, and those promises disagreeing.

## The signature key gap

When you write `("Alice", 42)` in MVEL3, the resulting tuple carries a signature key — `"(String, Integer)"` — that makes it a reifiable type. The interpreter infers this from the runtime values. The compiled transpiler infers it from the AST. Both paths agree when the tuple contains literals.

They stop agreeing when you use variables: `(name, age)`. The interpreter sees the values at runtime — `"Alice"` is a String, `42` is an Integer — and builds the key. The transpiler's `inferComponentType` method checks for literal types (`StringLiteralExpr` → String, `IntegerLiteralExpr` → Integer), then falls back to JavaParser's symbol solver. For context variables, the solver has nothing to resolve — these aren't Java declarations, they're MVEL context entries.

The fix was three lines. `inferComponentType` now checks the `TranspilerContext` for declared variable types before reaching for the symbol solver. The declarations are already there — `getTypeMap()` infers them from the runtime values at compile time. The information was available. Nobody was asking for it.

![Tuple signature key inference — before and after](images/2026-12-25-mdp11-signature-key-inference.svg)

## Two maps, one property

`RoutingTable.hasGetter()` decides whether a property is "core" — backed by a real getter on the Java class. It checks three patterns: `getX()`, `isX()`, and bare `x()`. The last one handles Java records, where `name()` is the accessor, not `getName()`.

`ReflectiveDataAccessor.buildGetterMap()` builds the map the proxy actually uses to dispatch calls. It checked two patterns: `getX()` and `isX()`. Records got a special fast path via `RecordComponent.getAccessor()`. But a non-record class with a bare-name method like `name()` would pass the routing table check and fail the accessor lookup.

The obvious fix — scan all zero-arg methods and add them as getters — broke graph traversal. `HashMap.values()`, `HashMap.size()`, `HashMap.keySet()` all qualify as zero-arg non-void methods. When graph pattern tests traversed a cyclic HashMap, the accessor suddenly discovered dozens of "properties" on it, and the traversal recursed into `values()` which contained the self-referencing node. Stack overflow.

The right fix was targeted: `findGetter()` falls back to a bare-name method lookup on demand, only when asked for a specific property that isn't in the standard map. The getter map stays clean for traversal — only `get*`/`is*` methods appear in `propertyNames()`.

## The supertype gap

`RoutingTable.build()` populates ordinals from `TypeDescriptor.properties()`. The TypeDescriptor only contains its own declared properties. When a type hierarchy is built manually — `Named` has `name`, `Aged` has `age`, `FullProfile` extends both and adds `email` — the routing table for `FullProfile` only saw `email`. The inherited `name` and `age` got ordinal -1.

This didn't surface with `InterfaceSchemaAdapter` because Java's `getMethods()` on an interface already includes inherited abstract methods. The adapter generates flat descriptors. But manually constructed hierarchies — the kind you'd build from JSON schema or a database — hit the gap.

The fix flattens inherited properties via `MetaModel.collectAllProperties()` before calling `build()`. Supertypes first, then own properties — so overrides win.

## The empty collection gap

No production code changed for this one. `MvelIterable` operations — `filter`, `map`, `take`, `distinct`, `findFirst`, and the rest — all handle empty collections correctly. The loop body never executes, the result is empty. But no test demonstrated this.

Twenty-five new TCK tests now cover every operation on empty iterables: the five the issue asked for plus every terminal (`count` returns 0, `any` returns false, `all` returns true by vacuous truth, `reduce` returns empty optional, `fold` returns identity). Six more verify the same operations on empty `List<T>` and `Set<T>` through the collection adapter path.

## The pattern

Each of these bugs had the same shape: component A promises something about the system (this property is core, this tuple has a type, this operation works on empty). Component B makes the same promise independently. They agree on the happy path. They disagree on the edge.

The fix in every case was the same too: make sure both promises come from the same source of truth. The transpiler now gets variable types from the context declarations, not by guessing. The accessor now matches the routing table's getter discovery. The routing table now gets its properties from the same hierarchy walk that `findProperty` uses.

Alignment isn't a feature. It's what breaks when you stop checking.
