---
layout: post
title: "Traits: From Foundation to Auto-Proxy"
date: 2026-12-17
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [traits, proxy, meta-model, auto-cast, compiled-mode, interpreted-mode]
series: issue-546-trait-map-interface-proxy
---

# Traits: From Foundation to Auto-Proxy

The design session gave us a spec and a plan. This session built the thing. Ten tasks across five batches, then three more features that weren't in the original plan — because building it revealed what was actually needed.

## What Changed from Design to Implementation

The spec described a MetaModel-first architecture: register types explicitly, cast through the MetaModel. That's the right foundation for Drools-style traits and Casehub's ontological modelling. But the issue's acceptance criteria were simpler: `((Foo) someMap).bar.name` should just work. No MetaModel setup. No registration ceremony. Cast a Map to an interface, get a proxy.

So we built both paths.

![Trait property routing — auto-cast and MetaModel paths](images/trait-property-routing.svg)

The auto-cast path detects interface + Map at the cast expression and creates a JDK Proxy on the fly. The MetaModel path routes through explicit type registration with required properties, type hierarchy, and pluggable accessors. Both converge on the same DataAccessor layer. Both work in compiled and interpreted modes.

## The Cast-Once Insight

The first round of tests all looked like `((Pet) pet).name()`. Every expression re-cast the Map. That's not how you'd actually use this — it defeats the purpose. The real usage is cast once at the boundary, then work typed:

```mvel
Pet p = (Pet) data;
p.name()      // no cast
p.species()   // no cast
p.age()       // no cast
```

Which led to the next question: if `pet` is *declared* as `Pet`, why cast at all? The answer is declaration-time proxying. Declare `add("pet", Pet.class)` in the builder, and `pet.name()` works without any cast. The runtime auto-proxies the Map value at variable binding time.

## Pure MetaModel — No Java Interface

The original plan assumed every trait has a corresponding Java interface. But for pure interpreted/dynamic scenarios — JSON processing, schema-driven validation, runtime-defined types — there's no Java class. The MetaModel alone defines the type.

Getting this to work in interpreted mode was straightforward: wire `TraitViewPropertyResolver` into the `EvalContext` resolver chain. Compiled mode was harder. The transpiler generates Java source code, and you can't cast to a type that doesn't exist in Java.

The solution: cast to `TraitView` instead of the type name, and rewrite property access to `traitView.get("property")`. The fiddly part was operator precedence — the generated code was `(TraitView) proxy.get("id")` instead of `((TraitView) proxy).get("id")`. One missing `EnclosedExpr` wrapper. The kind of bug that takes thirty seconds to fix once you see the generated code, and an hour if you don't.

## Where This Goes

We filed an epic (#676) with five children. The ones I'm most interested in:

**Core object + dynamic store (#682)** — a hybrid where fixed properties live on a Java class (JIT-optimised field access) and dynamic properties live in a Map or Triple store. The proxy routes transparently between them. This is the Drools/Casehub pattern, and it's what makes traits practical for production rule engines where hot properties need to be fast.

**JSON and YAML backing (#677, #678)** — DataAccessor implementations for JSON and YAML. Once these exist, `((Employee) jsonObject).department.manager.name` works directly over JSON without intermediate Map conversion.

**Interface intersection casts (#681)** — `(Customer & Billable) data` creates a proxy implementing both interfaces. The grammar already parses intersection types. The machinery already collects multiple interfaces. Just needs wiring.

Combined with OOPath (#545), this gives MVEL3 typed, navigable access over any backing store. At that point, there's no advantage to JQ — you get the same query power with a real type system behind it.
