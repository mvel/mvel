---
layout: post
title: "Beyond the Map"
date: 2026-12-22
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [trait-system, json, yaml, data-accessor, architecture]
series: issue-677-pluggable-data-accessors
---

# Beyond the Map

The trait system worked. Cast a Map to an interface, get a proxy that delegates getters and setters to map operations — no data copying, no POJO construction. But the system had a blind spot baked into two lines of code:

```java
if (nestedType != null && value instanceof Map) {     // coerceOrProxy
if (!type.isInterface() || !(value instanceof Map)) { // autoCast
```

Every decision about what could be proxied ran through `instanceof Map`. If your data wasn't a Map, you weren't getting a proxy. JSON libraries don't use Maps. Jackson has `ObjectNode`. Jakarta JSON-P has `JsonObject`. Neither extends `Map`. Both hold exactly the same kind of structured data that the trait system was built to handle.

The fix was obvious once you saw it: replace `instanceof Map` with `metaModel.findAccessor(value) != null`. If any registered `DataAccessor` knows how to read properties from this object, it's a valid proxy target. The Map was never the point — property access was.

## Two Models, One Contract

I wanted to build JSON and YAML support simultaneously. Not because YAML was urgent, but because designing against a single format is how you accidentally couple an abstraction to that format's assumptions. Jackson's `ObjectNode` is mutable — you call `set()` and it changes in place. JSON-P's `JsonObject` is immutable — `set()` can't work at all.

Building both forced honest answers to questions a single implementation would let you dodge. Where does primitive unwrapping happen? In the accessor — `IntNode` becomes `Integer`, `JsonNumber` becomes `int` or `long`. Where does nested proxying happen? In `coerceOrProxy`, which is format-independent. Where does array iteration happen? In the accessor's `get()`, which returns a `List<Object>` for array properties. The separation falls out naturally when you can't assume the backing model.

![Pluggable accessor architecture](images/pluggable-accessor-flow.svg)

The `DataAccessorProvider` SPI is a single method: `void registerOn(MetaModel metaModel)`. Implementations declare themselves in `META-INF/services`. Add a jar to the classpath, and `autoCast` picks it up on first use via `ServiceLoader`. No configuration, no wiring code, no factory of factories.

## The jq Question

With OOPath (#545) and interpreted mode, MVEL3 now has the pieces to be a typed query language over JSON documents. Parse a JSON string, cast to an interface, navigate with dot notation and OOPath expressions — `dept.getManager().getAddress().getCity()` works directly on a `JsonNode`, no deserialization needed.

That puts it in jq's territory. jq has four capabilities MVEL3 doesn't match yet: recursive descent (`..`), generator semantics (0-to-many implicit outputs), immutable update (copy-on-write), and streaming parsing. Of these, recursive descent is the one that matters most — and the hardest to reconcile with type safety. `../name` says "I don't know the path," which is exactly what a type system wants to know. A pattern-based approach — `../(Employee).name`, find any Employee anywhere and get its name — might thread the needle. Filed as #701.

## The 47 Ghosts

A side discovery: main hadn't compiled clean for several commits. Duplicate method definitions in `AssignmentTest` broke compilation, and stale class files in `target/` masked it. Fixing the compilation error revealed 47 test failures that had been invisible. The largest group — 35 interpreted-mode failures — traced to a single line: `InterpretedEvaluator.eval()` was copying the context map to prevent trait proxying from mutating it. Defensive, but wrong. Variable assignments in the copy never propagated back to the caller's map. Every test that checked `vars.get("x")` after an interpreted eval got `null`.

The fix was one word: remove the copy. Trait proxying into the caller's map is correct behaviour — the user declared a variable with a type, the runtime should store the proxied value. The defensive copy was protecting against something that wasn't a problem.
