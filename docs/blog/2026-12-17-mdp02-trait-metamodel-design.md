---
layout: post
title: "The Meta-Model Is the Vocabulary"
date: 2026-12-17
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [traits, meta-model, proxy, design, type-system]
series: issue-546-trait-map-interface-proxy
---

# The Meta-Model Is the Vocabulary

The idea behind #546 started simple: cast a Map to an interface, get a proxy that delegates getters to `map.get()`. Drools has done this for years with traits — `don()` a trait onto a fact, get typed access over an untyped store. Casehub's neocortex does the same with `Thing.as(Personable.class)`. Two systems I've built, both solving the same problem.

But I've been pushing at something bigger than proxy plumbing. There are two use cases that drive this, and neither is fully served by what Drools or Casehub have today.

The first is **type-safe access to typeless data**. Maps, JSON, document stores — anything where the structure is known but the runtime representation is a bag of key-value pairs. You want `((Employee) data).department.manager.name`, and you want the language to check the types, but you don't want to construct a POJO or copy data. The proxy gives you the syntax; the meta-model gives you the safety.

The second is **semantic ontological modelling**. An entity acquires roles not because a programmer wrote `implements Customer`, but because the data matches the conditions. A knowledge graph node becomes a Customer, Supplier, and Employee simultaneously — based on what the system observes, not what was declared at compile time. Drools traits were designed for exactly this, but they're deeply coupled to the Drools runtime. MVEL should own this capability at the language level.

## The Architecture That Fell Out

What emerged from the design session is a four-layer stack:

![Trait meta-model architecture](images/trait-metamodel-architecture.svg)

Schema sources (Java interfaces, JSON Schema, abstract classes) feed TypeDescriptors into a MetaModel registry. The meta-model describes types with properties, hierarchy, and subsumption — but includes no reasoning engine. It's the vocabulary, not the engine. Consumers like Casehub's trait rules, Drools' Rete, or a hypothetical DL reasoner layer reasoning on top.

At cast time, `TraitProxy.create()` selects a strategy based on what the TypeDescriptor provides. Interface? JDK Proxy. Abstract class? ByteBuddy (in an optional module). Meta-model-only type with no Java class? A `TraitView` that the interpreter resolves directly against the meta-model.

The access strategy is pluggable through `DataAccessor` — Map, POJO, JsonObject, Casehub's Thing, database-backed stores. The MVEL expression is always the same:

```mvel
((Employee) data).department.manager.name
```

Type safety comes from the meta-model at compile time. Only the access strategy varies underneath.

## What MVEL's Interpreted Mode Changes

Here's the thing that makes this different from Groovy's `withTraits()` or Kotlin's `by` delegation or any of the other trait systems I looked at across eleven languages: in MVEL's interpreted mode, you don't need a Java class at all.

A type defined purely by JSON Schema — with no corresponding Java interface, no code generation, no compilation — gets the same typed navigation syntax. The interpreter tree-walks the expression, checks the meta-model for the property types, and delegates to the accessor. Zero code generation. Fully dynamic structures with Java-like typed syntax.

No mainstream language does this. Groovy comes closest with runtime trait projection, but it's known to be buggy with stateful traits. TypeScript and Python protocols provide structural typing but it's static — the check happens before execution, not during it over arbitrary data. Self's slot-based objects are the philosophical ancestor, but Self never had a meta-model that could be fed from multiple schema sources.

MVEL's combination — runtime trait projection, pluggable meta-model over heterogeneous stores, interpreted-mode dynamic access — is genuinely novel territory.

## The Casehub Migration

If we get the meta-model right, Casehub migrates to it. Both neocortex and platform have their own type description systems today — neocortex's `SchemaField` records and platform's `ModelDescriptor` hierarchy. Both describe "this type has these properties of these types" independently of Java classes. MVEL's meta-model needs to be a superset.

The implementation details stay in Casehub. The triple storage, the table-based persistence, the CDI decorator that evaluates trait rules when nodes change — all of that remains Casehub's concern. MVEL provides the type system and the proxy mechanism. Casehub provides the backing store and the reasoning.

That's what "vocabulary, not engine" means in practice. The meta-model defines what types and properties exist. It doesn't decide when a trait applies or how it's stored.

## Looking Forward

The implementation plan has ten tasks across five batches. The foundation comes first — TypeDescriptor, PropertyDescriptor, MetaModel, DataAccessor — then the proxy layer, then the interpreter and transpiler integration, and finally the optional ByteBuddy module for abstract classes.

The bigger question is what this opens up. Once the meta-model exists, schema-driven access to any data format becomes a composition of two things: a schema adapter that feeds TypeDescriptors, and a data accessor that reads/writes the backing store. JSON Schema support is a schema adapter. Casehub migration is a data accessor plus moving SchemaField → TypeDescriptor. A lightweight DL reasoner — which we explicitly parked for now — is a consumer of the meta-model that infers trait membership from property constraints.

I'll blog the implementation as it lands. The first batch should be interesting — it's where the meta-model's API shape hardens against real code.
