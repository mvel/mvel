---
layout: post
title: "Ceylon Gave Us the Room"
date: 2026-12-22
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [collections, mveliterable, design, ceylon, kotlin]
series: issue-674-unify-collection-mveliterable
---

# Ceylon Gave Us the Room

Java developers have wanted `list.filter(x -> x > 3)` since Streams shipped in 2014. Java can't add it. MVEL3 can. The reason it can traces back to a language most people have forgotten.

## Why Java Can't

`java.util.List` has millions of third-party implementations. Adding a default `filter()` method risks colliding with existing methods on those classes. Even if the signatures don't collide, the return type problem remains: which `List` implementation should `filter()` return? `ArrayList`? `LinkedList`? `Collections.unmodifiableList`? The interface doesn't know, and the wrong choice breaks someone. Add the mutable/immutable split — Java never resolved that — and the problem is intractable at the language level.

Brian Goetz's team chose Streams: a separate pipeline that decouples "what" from "how." Clean, correct, and ceremonial. `list.stream().filter(x -> x > 3).toList()` works. It's also five extra tokens of ceremony every time.

## Why MVEL3 Can

Years ago, Gavin King designed Ceylon with reified generics — the idea that `List<String>` and `List<Integer>` should be distinct types at runtime, not erased to the same `List`. MVEL3 adopted the concept through its Reifiable types: `ReifiableArrayList`, `ReifiableHashSet`, and the rest. Each carries a `signatureKey()` that preserves what Java erases.

These Reifiable types exist because of Ceylon. They were built for type safety. But they created something else: **a collection hierarchy MVEL3 owns.** Not `java.util.List` with its millions of implementors. `ReifiableArrayList` with exactly one — us.

Because we own the types, we can add `implements MvelIterable<T>` and give every collection `.filter()`, `.map()`, `.flatMap()`, and the rest. No backwards compatibility problem. No return type ambiguity. No third-party breakage. The design space that reification created made collection operations possible, years after the original motivation.

## The Kotlin Model — and Challenging It

The obvious model is Kotlin's: eager operations on concrete collections, lazy on sequences. `list.filter { }` eagerly returns a new `List`. `sequence.filter { }` lazily wraps. We adopted this split — eager on Reifiable collections, lazy on `{T}` iterables.

But we didn't adopt it on faith.

Claude proposed a lazy-only approach: just implement `MvelIterable` with no overrides, let the defaults return lazy wrappers, and have users call `.toList()` to materialise. Simpler. Less code. I pushed Claude to adversarially challenge the claim that lazy-only was "better than Kotlin."

The challenge landed. No mainstream language makes lazy the default for concrete collection operations. Scala has `.view`, Rust has `.iter()`, Java has `.stream()` — all opt-in. A user who calls `.filter()` on a List and gets back something that isn't a List can't call `.size()` on it, can't assign it to `List<String>`, can't pass it to a method expecting `List`. The type surprise kills usability.

We also considered same-kind returns: `Set.filter()` returns `Set`, `List.filter()` returns `List`. This creates a matrix — `Set.filter()` returns `Set`, but `Set.map()` returns `List` (because map can produce duplicates that Sets silently drop). The user has to know which operations preserve kind and which don't. `take()` and `drop()` on a `HashSet` are semantically broken — there's no defined iteration order.

The Kotlin model — all eager operations return `List`, one rule, no matrix — survived every challenge. Not because it's Kotlin's, but because the alternatives were worse.

## What the Spike Found

Theory said the implementation was straightforward. The spike said otherwise.

`MvelIterable` has a default `stream()` method. So does `java.util.Collection`. When `ReifiableArrayList` implements both, Java can't choose between two unrelated defaults for the same method. Each Reifiable type needs an explicit `stream()` override — a one-liner, but invisible from the design.

The transpiler generates `List<String> names = new ReifiableArrayList<>(...)` but leaves the declared type as `List<String>`. JavaParser resolves methods on the declared type. `java.util.List` doesn't have `filter()`. So javac rejects the generated code. The fix: change the declared type to `ReifiableArrayList<String>` — both type and initialiser.

`TreeSet` inherits `first()` and `last()` from `SortedSet`, returning `T` directly. `MvelIterable.first()` returns `Optional<T>`. Same method name, incompatible return types — Java can't reconcile them. We renamed to `findFirst()` and `findLast()`, aligning with Java Stream conventions.

Three issues, all found by writing code. None predicted by design analysis.

## No Copies, Ever

We designed external collection wrapping — when a user passes a plain `ArrayList` from Java, wrap it in a `ReifiableArrayList` at the evaluator boundary. The implementation worked: wrapping generates the right code, tests pass.

Then I looked at what it actually did. Every external collection variable gets copied into a Reifiable wrapper. O(N) for every collection input, even if the user never calls `.filter()` on it. For a language targeting the broader Java community — not just small rule engine working memories — this is the kind of overhead that kills adoption.

No code must copy, ever. The wrapping was reverted. External collection support needs a zero-copy approach — a view wrapper or inline `MvelIterable.from()` at the call site. That's #699, queued.

## `{T}` as the Lazy Path

Where MVEL3 genuinely improves on Kotlin is `{T}`. Kotlin requires `.asSequence()` to enter lazy evaluation. Java requires `.stream()`. MVEL3: declare `{T}` and you're lazy. It's a type, not a conversion.

```mvel
{String} names = {"Alice", "Bob", "Charlie"};
names.filter(n -> n.length() > 3).map(n -> n.toUpperCase()).toList();
```

The lazy architecture is also the foundation for future auto-parallelism. The pipeline is declarative — it describes what to compute, not how. A future runtime could analyse the pipeline and choose sequential or parallel execution, the way a database query optimiser does. That's not in scope today, but the lazy `{T}` type is what makes it possible tomorrow.

## Meanwhile, the Community

While this was happening, an external developer — someone we'd never spoken to — found the MVEL3 repo, picked up issue #693 (bitwise compound assignments in interpreter mode), and submitted a clean PR with tests. We reviewed it, merged it. First unsolicited community contribution.

Nobody was told about MVEL3. The work is finding its audience.

![Collection operations architecture](images/674-collection-ops.svg)
