---
layout: post
title: "When Lists Learn to Filter"
date: 2026-12-26
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [transpiler, collections, performance, interpreter]
---

# When Lists Learn to Filter

MVEL3 collections have had `filter`, `map`, `flatMap`, and the rest of the MvelIterable operations since #674 — but only if the collection was created inside an MVEL expression. Pass a `java.util.List` from Java context into an evaluator, call `.filter()` on it, and javac rejects the generated code. `List` doesn't have `filter`. The collection is right there, the operation is right there, and the gap between them is a type system boundary.

The boundary-wrapping approach — copying every external collection into a Reifiable type at evaluator entry — was tried and reverted. It copied every collection variable O(N) even when no MvelIterable operations were used. In a rules engine evaluating millions of facts, that's GC pressure for nothing.

## The Kotlin pattern

Kotlin solved the same problem years ago. `java.util.List` doesn't have `filter` in Kotlin either — it's an extension function that the compiler rewrites to `CollectionsKt.filter(list, predicate)`. Instance methods take priority. The extension only fires when the native type can't handle the call.

MVEL3 already does something analogous for a different type gap. When you write `epistemicState > 0.5`, the OverloadRewriter detects that `>` can't work between `EpistemicState` and a numeric, finds `toCrisp()`, and rewrites the expression to `epistemicState.toCrisp() > 0.5`. Same principle: the type doesn't natively support the operation, so the transpiler bridges it.

The external collection fix follows the same pattern. In `MVELToJavaRewriter`, after the existing array and primitive rewriting passes, a new check fires: is the scope type an `Iterable` that isn't `MvelIterable`, and is the method one of the MvelIterable-only operations? If so, wrap the receiver:

```java
names.filter(n -> n.length() > 3)
  → MvelIterable.from(names).filter(n -> n.length() > 3)
```

`MvelIterable.from()` already existed — it's a one-liner that delegates iteration without copying. The transpiler just needed to know when to call it.

![MvelIterable bridging — before and after](images/2026-12-26-mveliterable-bridging.svg)

The method set is explicit: `filter`, `map`, `flatMap`, `take`, `drop`, `takeWhile`, `dropWhile`, `distinct`, `peek`, `toList`, `toSet`, `findFirst`, `findLast`, `count`, `any`, `all`, `none`, `reduce`, `fold`, `memoize`. Methods that exist on `Collection` already — `contains`, `isEmpty`, `stream`, `size` — resolve normally and never trigger wrapping. Instance methods take priority, exactly like Kotlin.

## The lazy trade-off

There's a semantic difference I chose to accept. MVEL-declared collections use eager semantics — `names.filter(...)` returns a `ReifiableArrayList`, materialised immediately. External collections with the `MvelIterable.from()` bridge get lazy semantics — `filter` returns a `FilteringIterable` that evaluates on demand.

For the common patterns — `names.filter(...).toList()`, `names.filter(...).count()`, `names.map(...).toList()` — the results are identical. The lazy path is actually more efficient for chains because it doesn't materialise intermediates. The difference only surfaces if you store a filtered result and call `List` methods on it, which isn't the typical MVEL use case.

## The interpreter side

The same session tackled two interpreter performance issues. `ReflectivePropertyResolver` was still using `Method.invoke()` for every property access — per-call access checks, argument boxing, the full overhead. Converting to `MethodHandle` via `publicLookup().unreflect()` at cache-build time removes that overhead. The existing `CACHE` infrastructure stays; it just stores `MethodHandleAccessor` instead of `MethodAccessor`.

The bigger win was `MethodInvoker`, which had no caching at all. Every `foo.getName()` call scanned `clazz.getMethods()`, matched by name and arity, walked interfaces for accessibility — the full reflective resolution path, repeated identically on every evaluation. A static `ConcurrentHashMap` keyed by `(receiverClass, methodName, argTypes)` now stores the resolved `Method` after first lookup. Same for `EvalContext.resolveClass()`, which was calling `Class.forName()` with import-list scanning on every type resolution.

These are the kind of changes that don't show up in feature lists but determine whether the interpreter is usable in production. A rules engine evaluating expressions 10,000 times over different data with the same types was doing 10,000 identical reflective scans. Now it does one.
