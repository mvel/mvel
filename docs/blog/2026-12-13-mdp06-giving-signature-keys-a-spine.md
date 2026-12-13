---
layout: post
title: "Giving Signature Keys a Spine"
date: 2026-12-13
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [reification, type-system, interpreter, parsing]
series: issue-643-reifiedtype-from-sig-keys
---

# Giving Signature Keys a Spine

Signature keys in MVEL3 were designed as cheap universal carriers — one interned string per tuple or generic collection. `"(String, Integer)"` for a tuple, `"Map<String, List<Integer>>"` for a nested map. The storage cost is one pointer and the interning ensures identity comparison works. For the transpiler, that's enough — it has the real `Class<?>` at compile time.

The interpreter doesn't have that luxury. It carries the signature key as a flat string, and any code that needs to know what types a tuple holds has to parse that string on the spot. Pattern matching, variance checks, serialization — every consumer repeating the same ad-hoc string surgery.

`ReifiedType` is the structured layer on top. A recursive descent parser handles both formats — tuples `(A, B, C)` and generics `Name<A, B>` — in a single pass, resolving each leaf name to its `Class<?>` eagerly against a well-known type table. The parser is about 60 lines. The grammar is tiny:

```
type     := name ('<' typeList '>')?
          | '(' typeList ')'
typeList := type (',' type)*
```

The interesting design choice was where to put the cache. `ReifiedType.parse()` is a pure function — give it a key and a ClassLoader, get back an immutable structured type. The cache lives on `TupleTypeRegistry`, which already owns signature key interning. A new `reify()` method interns the key first, then parses lazily:

```java
public ReifiedType reify(String signatureKey, ClassLoader cl) {
    return reifiedTypes.computeIfAbsent(
        resolve(signatureKey),
        k -> ReifiedType.parse(k, cl));
}
```

This means the `ReifiedType` carries the interned key reference — the same string instance the registry uses for identity comparison. No allocation, no duplicate parsing.

What this opens up: #640 (opt-in reified generics for domain classes) can build on `ReifiedType` directly — the structured representation is what variance checks and pattern matching will consume. The three tiers from that issue's design — automatic (tuples, collections), opt-in (domain classes), erased (everything else) — now have a common structured type to work with.
