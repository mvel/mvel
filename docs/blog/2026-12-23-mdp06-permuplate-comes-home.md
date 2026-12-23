---
layout: post
title: "Permuplate Comes Home"
date: 2026-12-23
entry_type: note
subtype: diary
projects: [mvel/mvel, mvel/permuplate]
tags: [permuplate, code-generation, tuples, type-design]
---

# Permuplate Comes Home

Permuplate started life in Quarkiverse — the right home for a Quarkus extension, the wrong home for a general-purpose code generator. Today I migrated it to the mvel GitHub org under `org.mvel.permuplate`, stood up CI, and published `1.0.0-alpha1` to GitHub Packages. MVEL3 can now resolve it as a build-time Maven plugin.

The migration itself was mechanical: 367 files touched, every `io.quarkiverse.permuplate` reference replaced with `org.mvel.permuplate`, the `quarkus-` prefix dropped from all artifact IDs. The quarkiverse parent POM gave way to a standalone one. The interesting part wasn't the migration — it was what happened next.

## The Tuple question

MVEL3 has seven hand-written Tuple records: `Tuple2` through `Tuple8`. Each is structurally identical — generic type params, record components, custom `equals`/`hashCode` (excluding `signatureKey`), a `component(int)` switch, static factory methods. Pure arity duplication. The kind of thing Permuplate was built to eliminate.

My first instinct was to keep them as records. Records are the right semantic fit for value types — immutable, pattern-matchable, `equals`/`hashCode` for free. Permuplate can generate records; the `TupleBuilders` example in the mvn-examples module proves it. Quick win.

But records can't extend other records. And that kills the property I actually need.

## Inheritance chaining

The original Permuplate `BaseTuple` template uses `@PermuteExtendsChain` to build an inheritance hierarchy:

```
BaseTuple (abstract)
  └── Tuple1<A>
       └── Tuple2<A,B>
            └── Tuple3<A,B,C>
                 └── ...
```

Each level adds one typed field, one getter/setter pair, and delegates out-of-range index access to `super`. The key property: a `Tuple3` IS-A `Tuple1`. Same instance, no copying, no wrapping.

![Tuple inheritance chain vs flat records](images/tuple-inheritance-vs-records.svg)

This matters for OOPath. When you traverse `person / address / city`, you're progressively binding variables. After matching `person / address` you have a `Tuple2`. After matching `city` you extend it to a `Tuple3` — but code that only needs the first two bindings still works, because `Tuple3` IS-A `Tuple2`. Pass the same object through every stage of the pipeline. The receiver doesn't know or care how many bindings were added downstream.

With flat records, you'd need to construct a new Tuple3 from the Tuple2's components plus the new binding. Every stage creates a new object. Every consumer that accepts a Tuple2 needs an overload or adapter for Tuple3.

The trade-off is real: I lose record pattern matching (`case Tuple3(var a, var b, var c)`) and the automatic `equals`/`hashCode`. But Permuplate generates the custom `equals`/`hashCode` I need anyway (excluding `signatureKey`), and the subsumption property is worth more than destructuring syntax for MVEL3's use cases.

## The cross-product trick

The functional types — Function, Predicate, Consumer — are simpler. They're `@FunctionalInterface` interfaces, not classes, so there's no inheritance question. The interesting part is the template design.

Permuplate's `@PermuteVar` annotation lets a single template generate multiple families via cross-product. One template file, with macros for the method name and return type, produces both Consumer1–Consumer8 and Predicate1–Predicate8. Sixteen interfaces from one source file. Function gets its own template because it has an extra return type parameter `R` that the others don't.

This is the kind of thing that makes Permuplate genuinely novel: the template is valid, compilable Java. The IDE can navigate it, refactor it, type-check it. No Freemarker, no code-gen scripts, no committed generated files.

## What this opens up

The immediate next step is writing the templates and wiring the Maven plugin into `mvel3-core`. But the design conversation surfaced a bigger picture.

MVEL3 has arity-varied patterns everywhere: OOPath builders need typed step accessors at each arity level. MatchContext needs N typed bindings. Graph pattern matching needs typed multi-step traversals. Each of these is currently either hand-written per arity or not yet implemented because the boilerplate cost was too high.

Permuplate changes that cost equation. When generating an 8-arity type family costs one template file, the design question shifts from "can we afford the boilerplate?" to "what's the right type hierarchy?" That's a better question to be answering.
