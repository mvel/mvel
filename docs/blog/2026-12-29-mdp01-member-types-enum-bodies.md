---
layout: post
title: "Teaching the Bytecode Backend About Nesting"
date: 2026-12-29
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bytecode, irbuilder, nested-classes, enums]
series: issue-767-static-nested-class-support
---

# Teaching the Bytecode Backend About Nesting

The bytecode backend has been compiling top-level classes, interfaces, and enums
since it landed. But the moment a class declared a type inside itself — a static
nested class, an inner class, a member enum — `buildMembers()` hit an else clause
and threw `UnsupportedConstructException`. Same story for enum constants with
constructor arguments or class bodies. All three fell back to javac in `prefer`
mode.

Two issues closed today: #767 (member types) and #769 (enum constants with args
and bodies). Between them, the backend now handles the full range of Java's type
nesting.

## Member types: the ordering constraint

The interesting problem wasn't recognising member types in the members loop — that's
a couple of `instanceof` branches. The interesting problem was *when* to build them.

A member type can reference the outer class's fields. `class A { int n = 3; class B
{ int f() { return n; } } }` — B needs to know A has a field `n`, which means A's
stub must exist in the hierarchy before B is built. But the stub is created partway
through `buildMembers()`, after fields are declared but before method bodies are
compiled.

![Member type build ordering](images/2026-12-29-member-type-flow.svg)

The fix: collect member type declarations during the members loop, but defer
building them until after the stub block. By that point, the outer class's stub
exists and the inner class's `classWithField()` lookups find what they need.

For non-static inner classes, the existing `hasOuterInstance` machinery — the same
code that handles local classes and anonymous classes — handles passing the outer
`this` through constructors. I added `new Outer().new Inner()` syntax (qualified
inner class creation) which was previously rejected. The scope expression evaluates
to the outer instance, which gets passed as the first hidden constructor argument.

## Enum constructors: the hidden parameters

Java enum constructors have two parameters the user never sees. When you write
`Coin(int cents)`, javac generates `<init>(String $name, int $ordinal, int cents)V`.
The name and ordinal are prepended, passed from `<clinit>` when each constant is
created, and forwarded to `Enum.<init>`.

![Enum constructor anatomy](images/2026-12-29-enum-constructor-anatomy.svg)

I added `isEnum` to `ClassContext` and `enumName`/`enumOrdinal` to `MethodContext`.
These slot into the existing hidden-parameter machinery:

- `withPassed()` already prepends outer-instance and captured-variable descriptors.
  Adding `(String, int)` for enums was three lines.
- `declarePassed()` already creates the hidden parameter locals. Adding two more
  for enums was four lines.
- `implicitSuperCall()` needed an enum branch to call `Enum.<init>(name, ordinal)`
  instead of `super()`.
- `passedTo()` needed to forward enum params for `this()` delegation.

The pattern is clean because the existing code was already designed for hidden
constructor parameters. Enums just added a new category.

## Enum class bodies: anonymous subclasses

Each enum constant with a body becomes an anonymous inner class. `ADD { int
apply(int a, int b) { return a + b; } }` generates `Operation$1 extends
Operation`. The enum class drops `ACC_FINAL` because it now has subclasses.

The anonymous class gets a forwarding constructor — it receives
`(String, int, ...args...)` and passes everything to `super(...)`. I build
the constructor manually in `buildEnumConstantBody()` and mark the declaration
as anonymous so `buildMembers()` skips its own constructor generation.

A review catch: I'd set `isEnum = true` on the anonymous subclass's `ClassContext`.
Wrong — the anonymous class extends the enum, it doesn't directly extend
`java.lang.Enum`. Setting `isEnum` would have caused `withPassed()` to
double-prepend `(String, int)` if a `this()` call ever appeared in the body.
Harmless today, a latent bug tomorrow.

## What this opens up

The queue has #770 (records), #774 (sealed classes), and eventually #772
(incremental compilation). But the bigger shift is using IR as the common
backend for all three compilation outputs — transpiler, interpreter, and
bytecode. Each backend currently has its own feature gaps. Unifying on IR
means features get implemented once at the IR level and each emitter just
translates. That's the next priority.
