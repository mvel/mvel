---
layout: post
title: "Split-Routed Trait Proxying: Core Objects Meet Dynamic Stores"
date: 2026-12-17
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [traits, proxy, bitset, drools, design]
series: issue-682-core-object-dynamic
---

# Split-Routed Trait Proxying: Core Objects Meet Dynamic Stores

The #546 trait system proxies over a single backing store. A Map gets cast to an interface, and every property routes to `map.get("name")`. Clean. Simple. But real entities aren't just Maps.

A `Person` has `name` and `age` as fixed Java fields. A clinical observation system adds `condition`, `treatment`, `cost` dynamically. The Person class doesn't change. The entity just becomes castable to `ClinicalPatient` by gaining properties at runtime. The proxy needs to know: for `getName()`, call the POJO getter. For `getCondition()`, hit the Map.

This is the core+dynamic split, and it's the problem Drools solved with ASM code generation fifteen years ago.

## The BitSet routing table

I went looking at the Drools trait code in `/projects/drools/drools-traits/`. The `TraitRegistryImpl.bind()` method builds a `BitSet` for each trait+core pair. For each property in the trait, it checks whether the core class has a matching field. If yes, bit is set. If no, it's a soft field that goes to the dynamic Map.

```java
BitSet bitmask = new BitSet(traitDef.getFields().size());
for (FactField field : traitDef.getFields()) {
    FieldDefinition concreteField = traitableDef.getFieldByAlias(alias);
    if (concreteField != null) {
        bitmask.set(j);  // hard field — routes to core
    }
}
```

One bit per property. `mask.get(ordinal)` is a single word-level operation. The routing decision costs essentially nothing at access time.

Drools then used ASM to generate bytecode where each getter was hardcoded to either `core.getName()` or `store.get("salary")`. That part I didn't want to replicate. Runtime bytecode generation with ASM is powerful but painful to maintain and impossible to debug. MVEL3 needed the same dispatch speed without the code generation.

## What we built

The `RoutingTable` captures the routing decision as data, not generated code. At proxy creation time, it reflects on the core class, assigns each TypeDescriptor property an ordinal, and builds a BitSet where bit=1 means "core" and bit=0 means "dynamic."

![Core+dynamic routing architecture](images/core-dynamic-routing.svg)

The `CoreTraitInvocationHandler` holds two references — the core POJO and the dynamic Map — and dispatches through the registered `DataAccessor` for each. This was a deliberate choice: we could have stored `Method` objects and called them directly, bypassing the accessor abstraction. That would have been faster but would silently ignore custom DataAccessors registered for the core type. The accessor IS the abstraction.

The `IdentityHashMap<Method, Integer>` for ordinal lookup turned out to need careful handling. `Class.getMethod()` and `Class.getMethods()` don't guarantee identity-equal `Method` objects across calls. The fallback resolves by property name when the identity lookup misses — a one-time cost that makes the lookup reliable across JVM implementations.

## Core wins on duplicates

When the dynamic store has a `"name"` entry and the core also has `getName()`, core wins. The BitSet marks it as a hard field and the proxy never checks the dynamic store for it. This matches Drools' behaviour and the mental model: core properties are structural identity. If you need to override a core property, that's a different core class.

The dead-data consequence is real though — writing `store.put("name", "Bob")` has no visible effect on what the proxy returns for `getName()`. We log this at proxy creation time.

## Any class as core

Drools used `CoreWrapper` — an ASM-generated subclass that made any POJO implement `TraitableBean`. The wrapper held the original POJO plus the dynamic Map and delegated every method.

We didn't need that. The proxy holds both references directly. Any class works as a core because the routing table reflects on whatever class you hand it. No wrapper, no marker interface. `TraitProxy.create(metaModel, "Employee", person, store)` — the two-argument overload is the entire API.

## The strategy question

I raised the idea of a generated Java source proxy via `KieMemoryCompiler` for zero-overhead dispatch. The design review pointed out that `KieMemoryCompiler` is a Drools dependency MVEL shouldn't take, and that `LambdaMetafactory` is the JVM-native high-performance path. The `DispatchStrategy` enum is in place — `JDK_PROXY` works now, `LAMBDA_META_FACTORY` is declared for when someone needs it.

The default InvocationHandler path is fast enough for scripting contexts. The BitSet+ordinal lookup adds two operations over a direct method call. For a rules engine running millions of property accesses per second, the LambdaMetafactory path will bind `MethodHandle`s to core getters and cache them per (TypeDescriptor, coreClass) pair.

## What comes next

Three issues came out of the code review: the ByteBuddy path needs nested proxying and type coercion (#684), the routing table should collect supertype properties for manual TypeDescriptor hierarchies (#685), and `ReflectiveDataAccessor` doesn't recognise record-style bare-name getters (#686). None blocks current use but they're real gaps for edge cases.

The bigger question is MVEL syntax for core+dynamic. Right now you create the proxy in Java and pass it into MVEL expressions. A syntax that lets MVEL expressions declare the pairing directly — something like `((Employee) person with store)` — would make the feature feel native rather than API-driven.
