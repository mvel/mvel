---
layout: post
title: "When the Types Compose"
date: 2026-12-25
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [oopath, permuplate, type-algebra, pathbuilder, functional-interfaces]
series: issue-725-pathbuilder-api-parity
---

# When the Types Compose

The PathBuilder we shipped in #720 did one thing: walk an object graph
with type safety at each step. `Hospital::departments` → `Department::teams`
→ `Team::members`. Method references, compile-time validation, clean
chaining. But it had no memory. The filter at step 3 couldn't see the
department from step 1. The terminal returned leaf elements stripped of
their path context.

That changes with #725. The PathBuilder now accumulates a `BaseTuple`
through every traversal step, threading cross-step state from root to
leaf. A filter at any depth can reference values from earlier steps:

```java
OOPath.<Hospital>query()
    .path(Hospital::departments)
    .path(Department::teams)
    .path(Team::members)
    .filter((doctor, ctx) -> doctor.salary() > ((Department) ctx.get(0)).budget() * 0.3)
    .<Doctor>select()
    .toList(hospital);
```

The cast to `Department` is ugly — `ctx.get(0)` returns `Object`.
That's deliberate. #724 adds `pathN()` with typed tuple parameters,
which eliminates the cast entirely. The untyped foundation had to come
first.

## The type algebra

The real story isn't the PathBuilder. It's what had to exist before the
PathBuilder could work.

MVEL3 already had `Tuple1` through `Tuple8` — Permuplate-generated,
inheritance-chained, with typed accessors and `as()` projection to
any matching record. What it didn't have was their functional
counterpart: `Function1` through `Function8`, `Predicate1` through
`Predicate8`, `Consumer1` through `Consumer8`. The SAM methods existed,
generated from two Permuplate templates. The combinators didn't.

`andThen` on `Function3<A, B, C, R>` needs to return `Function3<A, B, C, V>`,
not `Function1<A, V>`. The lambda body needs `(a, b, c) -> after.apply(this.apply(a, b, c))`,
not `(a) -> ...`. Both the return type and the body must scale with arity.
That means `@PermuteReturn` and `@PermuteBody` on interface `default`
methods — something Permuplate didn't support.

![MVEL3 multi-arity type algebra](images/pathbuilder-type-algebra.svg)

I filed two permuplate issues: #148 for default method annotation
processing, #149 for `inline=false` annotation processing. Both were
blocking. Both got fixed the same day. Once they landed, the combinators
dropped in cleanly — `and()`, `or()`, `negate()` on every `PredicateN`,
`andThen()` on every `FunctionN` and `ConsumerN`, all scaling with arity
through a single Permuplate template.

The bridge methods followed: `Tuple3<A, B, C>.map(Function3<A, B, C, R>)`
applies a function to the tuple's contents without unpacking. The tuple
IS the argument list. The function IS the operation. Three type families,
one compositional algebra.

## What the PathBuilder consumes

The PathBuilder is the first consumer of this algebra, not its purpose.
`StepDef` stores `Function2<Object, BaseTuple, Iterable<?>>` and
`Predicate2<Object, BaseTuple>` — uniform internal representation. The
12 public overloads (`path`, `pathArray`, `pathSingle`, each with and
without inline filters) wrap `Function1` and `Predicate1` into this
internal form. `PatternGuard` now extends `Predicate2<Object, BaseTuple>`,
collapsing the parallel type hierarchy in the graph pattern engine.

The terminal `fn()` maps leaf + accumulated tuple to a projected type:

```java
.fn((doctor, ctx) -> new DeptDoctor(
        ((Department) ctx.get(0)).name(),
        doctor.name()))
```

Again, the cast disappears with #724's typed tuples. The plumbing is
ready for it.

## The Permuplate arc

This session surfaced a pattern I hadn't expected going in. The design
work for #725 kept hitting Permuplate limitations — annotations ignored
on default methods, annotations ignored with `inline=false`. Each
limitation got filed as an issue. Each got fixed. Each fix unblocked
the next piece of the MVEL3 design.

The PathBuilder also moved from inner classes (`PathBuilders.PathBuilder2`)
to top-level classes (`PathBuilder2`) using `@PermuteOmit(when = "i == 8")`
for compile-time method suppression. `PathBuilder8` has no `path()`
method — not because it throws at runtime, but because the method
doesn't exist. The compiler catches the error.

Three Permuplate templates now generate the full type algebra: 48 types
from 3 template files. The templates aren't just code generation — they're
the mechanism that makes multi-arity type safety practical in Java. Without
them, each `FunctionN` combinator would be hand-written eight times.

#724 is next — `pathN()` countdown builders with typed tuple parameters.
The foundation is in place.
