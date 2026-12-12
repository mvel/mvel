---
layout: post
title: "Reified Generics Without the Overhead"
date: 2026-12-12
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [type-system, generics, reification, tuples, collections, transpiler]
series: issue-609-type-safe-tuples
---

# Reified Generics Without the Overhead

Continues from [Tuple Types and Identity](2026-12-11-mdp03-tuple-types-and-identity.md).

Java erases generics. `List<String>` and `List<Integer>` are the same class at runtime. `Tuple2<String, Integer>` and `Tuple2<Integer, String>` — identical. Everyone who's worked with Java has eaten the `ClassCastException` three layers away from where the wrong type went in.

MVEL3 now preserves generic type info for the types it creates. Not all generics — that's what Ceylon tried and the runtime cost was real. Just tuples and collections: the containers where erasure actually bites.

## The One-Pointer Design

Every MVEL-created tuple and collection carries a `signatureKey` — a human-readable string like `"(String, Integer)"` or `"List<String>"`. One extra field, one pointer. That's the total overhead.

The key idea that made this cheap: separate the stores by what you know at parse time versus what you only know at runtime.

**Static path** — types are visible in the source code. `(String, Integer) pair = ("Alice", 42)` has the types right there. The transpiler emits them as string literals (auto-interned by the JVM). The interpreter resolves them once at parse time. Plain `HashMap`, immutable after setup. Zero cost at evaluation time.

**Dynamic path** — types depend on variable values that change per evaluation. A `ConcurrentHashMap` for thread safety. You only pay concurrency costs when static resolution is genuinely impossible.

Both paths converge to the same result: one pointer in the tuple or collection, pointing to a deduplicated string. No wrapper objects, no allocation at creation time beyond the string itself (which is reused).

![Type identity: two paths, one pointer](images/628-reifiable-type-identity.svg)

## Reifiable Collections

The harder question was collections. Tuples are MVEL-owned — I can put any field I want on `Tuple2`. But `ArrayList` is a JDK class. I can't add a `signatureKey` field to it.

The answer is subclassing. `ReifiableArrayList<T> extends ArrayList<T>` with one extra field. Same pattern for `LinkedList`, `HashSet`, `TreeSet`, `HashMap`. Each implements a shared `Reifiable` interface with `signatureKey()`. The `Tuple` sealed interface now extends `Reifiable` too — tuples and collections share the same type identity mechanism.

![Reifiable collection hierarchy](images/628-reifiable-collection-hierarchy.svg)

The transpiler change was mechanical: expand the collection-type map, pass the signature key as the first constructor argument for reifiable types. `List<String> x = ["a", "b"]` now produces `new ReifiableArrayList("List<String>", Arrays.asList("a", "b"))` instead of `new ArrayList(Arrays.asList("a", "b"))`.

One deliberate exception: `Set` still maps to `LinkedHashSet` (not reifiable). Insertion-order preservation matters more than type identity for the most common set use case. Explicit `HashSet<String>` or `TreeSet<String>` target types get reifiable versions.

## What This Doesn't Cover

This isn't universal reified generics. `Optional<String>` is final — can't subclass it. A user's `Box<T>` — MVEL doesn't know about it. The boundary is clear: if MVEL creates it (tuples, collection literals), it carries type info. If Java creates it and passes it in, generics are erased unless the caller opts in via `MvelTypes.list(String.class, myList)`.

That boundary turns out to be well-aligned with where erasure actually hurts. Domain classes like `Person` or `Order` rarely need runtime generic discrimination. It's the containers — lists, sets, maps, tuples — where you lose track of what's inside.

## Why Not `instanceof`?

The original issue imagined lazily generating concrete record classes — `ReifiedTupleStringInteger` — so you could use standard `instanceof`. Two problems killed that idea.

First, `instanceof` needs a class known at compile time. Lazy generation means the class doesn't exist when the transpiler emits code. You'd have to rewrite pattern matching to specialised checks anyway.

Second, records are final. You can't extend `Tuple2` to create a subclass. The reified class would need to be a standalone implementation of the `Tuple` interface, which undermines the simplicity of the record design.

The signature key solves the same problem without either issue. `.equals()` comparison on short strings is essentially free — Java's `String.equals()` already checks reference equality first, and the JIT inlines the rest.

## The Opt-In Extension Point

I filed #640 for the natural next step: an opt-in `Reifiable` interface (or `@Reifiable` annotation) for user domain classes. MVEL's own types already dogfood the same interface. The idea is that MVEL ships the mechanism, users opt in where they need it. Three tiers: automatic for tuples and collections, opt-in for domain classes, erased for everything else. Kotlin validates that partial reification works — `reified` only in inline functions, and nobody complains.
