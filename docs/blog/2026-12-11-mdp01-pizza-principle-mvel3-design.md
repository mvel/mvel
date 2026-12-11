---
layout: post
title: "The Pizza Principle"
date: 2026-12-11
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [language-design, transpiler, ceylon, kotlin, tuples, collections, null-safety]
---

# The Pizza Principle

Martin Odersky's Pizza language got one thing exactly right: it was Java with more. Every valid Java program was a valid Pizza program. New features compiled down to what a Java developer would write by hand. No new runtime, no new SDK, no ecosystem fork. Pizza's generics literally became Java generics. The language succeeded by feeding back into Java rather than competing with it.

Ceylon got it wrong. Gavin King designed a beautiful language — arguably better than Kotlin in many respects — but it became its own ecosystem. Own SDK, own toolchain, own IDE support. Once you need all of that, you're competing with Java rather than enhancing it. Kotlin won that race by staying close: same JVM, same stdlib, full Java interop, IntelliJ backing.

I want MVEL3 to follow the Pizza path: a strict superset of Java where every feature is sugar that transpiles to plain Java source code. The constraint is simple — Java syntax keeps Java semantics. MVEL adds new syntax only where Java has a gap. And unlike Kotlin, MVEL3 transpiles *to Java source*, not directly to bytecode. The generated output is readable, debuggable Java that any Java developer can understand.

This session was about mining Ceylon for ideas that survive that filter.

## Tuples

Java has no tuple type. Libraries like Pair and Triple require imports and cap out at a fixed arity. MVEL3 can generate the right type for any arity:

```mvel
var person = ("Alice", 42, true);    // inferred as (String, Integer, Boolean)
var (name, age, _) = person;         // destructuring, _ discards
```

Transpiles to `Tuple3.of("Alice", 42, true)` and `component1()`/`component2()` calls. Generic TupleN classes by default — cheap, no generation overhead. Each instance carries an interned signature key so if runtime type info is ever needed (pattern matching, reflection), a registry can lazily generate a concrete record class on demand. Pay-as-you-go reification. The signature keys are static final constants, known at compile time — one pointer per instance to a shared string.

We chose parentheses `(a, b, c)` over square brackets because `[]` is already claimed for a better purpose.

## Collections — Unified Creation, Explicit Types

The bracket allocation fell out of one question: where does Java have gaps?

Java already has `List.of()`, `Map.of()`, `new String[]{}`. Those work. They're verbose, but they work. What Java doesn't have is a concise creation literal. And what Java definitely doesn't have is tuples.

So MVEL3 adds the literals but doesn't reinvent the types:

```mvel
var names = ["Alice", "Bob"];         // List<String> — default
var[] names = ["Alice", "Bob"];       // String[] — array
[String] names = ["Alice", "Bob"];    // String[] — explicit MVEL array type
String[] names = ["Alice", "Bob"];    // String[] — Java syntax, unchanged
List<String> names = ["Alice", "Bob"]; // List<String> — Java syntax, unchanged
["name": "Alice", "age": "30"]        // Map — existing MVEL syntax
```

One creation literal `[a, b, c]`. The declared type tells the transpiler what to generate. `var` defaults to `List<T>` because that's what you reach for 90% of the time. `var[]` gives you an array when you want one. `[T]` is MVEL's cleaner alternative to Java's `T[]` trailing bracket syntax.

![MVEL3 bracket allocation](images/609-bracket-allocation.svg)

The key insight: `[T]` and `var[]` are new MVEL syntax that Java doesn't have — no conflict. `String[]` and `List<String>` keep their exact Java semantics. The Pizza constraint is satisfied.

## Primitives as First-Class

This one still makes me angry at Java 1.0. Primitives and objects are separate type hierarchies because Java had arrays before generics. MVEL3 papers over that:

```mvel
int[] scores = [1, 2, 3, 4, 5];
var high = scores.filter(s -> s > 3);
var total = scores.sum();
var doubled = scores.map(s -> s * 2);
```

The transpiler routes to `IntStream`, `LongStream`, `DoubleStream` — no autoboxing. Method calls on primitive values (`42.toString()`) lower to static utility calls (`Integer.toString(42)`). The user writes collection-style code on primitives, the transpiler picks the fastest unboxed path.

Project Valhalla has been promising this since 2014. MVEL3 ships it now, via transpilation, using the Java APIs that already exist. If anything, it puts pressure on Java to deliver Valhalla — the transpiler proves the feature works using Java's own types. The argument is unanswerable: "your language already supports this, you're just not letting people write it."

## Null Safety

MVEL3 already had `!.` for null-safe navigation — Drools heritage. We're switching to `?.` because every modern language uses it, and MVEL3 in file mode is its own language now. Adding `?:` elvis for null defaulting.

But the operator is a band-aid. The real win from Ceylon is `String?` — nullable types in the type system with compile-time enforcement:

```mvel
String name = null;             // COMPILE ERROR — String is non-null
String? name = null;            // OK — explicitly nullable
name.length();                  // COMPILE ERROR — not narrowed
if (name != null) {
    name.length();              // OK — flow typed to String
}
String safe = name ?: "default"; // OK — elvis guarantees non-null
```

`String?` lowers to plain `String` in Java — no `Optional` overhead. Safety is entirely at compile time. For Java interop, we follow Kotlin's platform type model: Java methods with `@Nullable`/`@NonNull` annotations are respected; unannotated Java returns are platform types where the user chooses.

## File Mode

This design session surfaced a tension that's been building: these features only make full sense in whole source files, not in one-line expressions. MVEL3 started as an expression language — pass a string, get a result. The pipeline already produces full Java compilation units. The entry point is just scoped too narrowly.

Both modes coexist. Expression mode stays for Drools inline expressions. File mode compiles `.mvel` files as complete Java alternatives — classes, methods, fields, everything. The expression mode is a subset of file mode, not a separate thing.

This does need source-mapped error reporting — when javac reports an error at generated line 47, the user needs to see MVEL line 12. JSR-45 SMAP handles debugger support (JSP has used it for 20 years), and ASM can rewrite line number tables in bytecode. The machinery exists.

## What's Next

Seven issues filed (#618–#624) covering everything from tuples to source maps. The design constraint held throughout: every feature transpiles to valid, readable Java. No new runtime, no new SDK. The generated output is what a Java developer would write by hand, just with less ceremony.

There's also an idea logged to systematically mine Ceylon for more features that pass the Pizza filter. Candidates: string interpolation, comprehensions, default parameters. The filter stays the same — if it needs its own ecosystem, it's out. If it transpiles to what you'd write by hand, it's in.

MVEL3 as a transpiler is a staging ground for Java's future. Features that work here, proven in production through Drools, become the evidence base for what Java should adopt natively.
