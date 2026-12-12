---
layout: post
title: "Don't Build Half a Type System"
date: 2026-12-12
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [language-design, null-safety, type-system, operators]
---

# Don't Build Half a Type System

I had an issue queued — #621, "Compile-time null safety with String? nullable types." The design was clean: `String` is non-null by default, `String?` is nullable, flow typing narrows after null checks, the transpiler refuses `String x = null`. Inspired by Ceylon and Kotlin. It looked right on paper.

It was wrong for MVEL3.

## The ownership problem

Compile-time null safety works when you own the entire type system. Kotlin achieves it because every variable, every return type, every parameter has a known nullability. The compiler sees everything.

MVEL3 owns almost nothing. An expression like `$p.address.city` calls `getAddress()` and `getCity()` on Java objects. Those methods return `Address` and `String` — with no nullability information. The transpiler can't distinguish "this method never returns null" from "this method sometimes returns null" without annotations that don't exist on 99% of Java code.

A `String?` that only works for MVEL-declared variables but treats every Java return as "probably fine" is worse than no null safety at all. It teaches users to trust a guarantee that doesn't hold. The NPEs that actually hit users in rule expressions don't come from MVEL variables — they come from Java method chains. That's the real problem, and nullable type syntax on MVEL declarations doesn't touch it.

## Kotlin's answer — and why it's expensive

Kotlin solved the Java interop problem with platform types: a third nullability state meaning "unknown, use at your own risk." Unannotated Java `String` becomes `String!` — not `String`, not `String?`, but a type the compiler deliberately leaves ambiguous. The user decides how to treat it.

That's intellectually honest. But it required deep integration: the compiler tracks platform types through inference, smart casts, and diagnostics. It's a substantial type-checker feature, not a syntax addition. Building that inside MVEL3's transpiler pipeline would be building a type checker. The cost only makes sense when the language owns enough of the type surface to deliver on the guarantee — and MVEL3's expressions, whether embedded in a rule engine or running standalone, are calling into Java objects that carry no nullability information.

## What users actually need

The question from first principles: what are the three things you can do when a value might be null?

1. **Propagate it.** If the target is null, return null and let the caller decide.
2. **Default it.** If the target is null, use a fallback value.
3. **Crash.** If the target is null, something is wrong — fail loudly.

![The null operator trio — three responses to potential null](images/null-operator-trio.svg)

MVEL3 now has an operator for each:

```mvel
$p?.name              // propagate — returns null if $p is null
name ?: "unknown"     // default — returns "unknown" if name is null
$p!.name              // assert — throws NPE if $p is null
```

No type annotations needed. No false compile-time guarantees that evaporate at the Java boundary. The user makes an explicit choice at each potential null site, and the semantics are visible in the syntax.

## The rule about half measures

A type system person would say: don't build half a type system. Either own the full nullability story — including Java interop, inference, and flow typing — or don't pretend to. The honest answer for a transpiler that delegates to Java's type system is runtime operators with clear semantics, not compile-time types that only cover the variables you declared yourself.

I rescoped #621 from "String? nullable types" to just `!.` non-null assertion. The implementation was four lines in the interpreter and twenty in the transpiler. The design decision — what not to build — was the real work.
