---
layout: post
title: "When the Generator Pushes Back"
date: 2026-12-24
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [permuplate, code-generation, tuples, type-design, implementation]
series: issue-717-adopt-permuplate-arity-types
---

# When the Generator Pushes Back

Yesterday's entry designed the Permuplate-generated Tuple hierarchy on paper. Today I built it. The plan was clean: three template files, top-level classes, static factories, a signatureKey constructor. The implementation fought back on every point — and the result is better than the plan.

## Three collisions

Permuplate's Maven plugin has two code paths: `generateTopLevel` for separate class files, and `InlineGenerator` for nested classes inside a parent. The plan specified `inline = false` for top-level Tuple2–Tuple8. The plugin generated the files. But `@PermuteExtendsChain`, `@PermuteBody`, and `@PermuteValue` only run in the inline path. The top-level output was structurally correct — right class names, right fields — but no inheritance chain, no body replacements, no size initialization. Seven source files of wrong code.

The fix: `inline = true`. All tuple classes become inner classes of `BaseTuple`. The import path changes from `org.mvel3.units.Tuple2` to `org.mvel3.units.BaseTuple.Tuple2`, but the class name `Tuple2` stays the same at every call site.

The second collision was `of()` factories. The template declares a field `a` with `@PermuteDeclr`, which propagates the rename `a → b` to the entire class for Tuple2. That includes the `of(A a)` method parameter and its body `new Tuple1<>(a)` — which becomes `new Tuple1<>(b)`. A static factory that references a non-static field. The generation is mechanically correct (the propagation rule says "rename all occurrences"), but the result is nonsense.

The third collision was the signatureKey constructor. The extends-chain transformation converts `this.a = a` to `super(a)` and adds `this.b = b` for new fields. But `signatureKey` is a BaseTuple field — the transformation treated `this.signatureKey = expr` as an inherited field assignment and corrupted it. `@PermuteValue` then targeted the wrong statement index, replacing the signatureKey expression with the arity integer.

![Plan → Limitation → Adaptation](images/permuplate-adaptation-flow.svg)

## What the constraints produced

Each collision forced a simpler design than the plan specified.

No top-level classes → all tuples live inside `BaseTuple`. The containment relationship is explicit in the type system. `BaseTuple.Tuple3` tells you exactly where it lives. The old `Tuple3` floating loose in the package was less informative.

No `of()` factories → construction uses `new Tuple2<>(a, b)` directly. The old factories existed to default the signatureKey parameter. With `BaseTuple.withKey(tuple, key)` as a static utility, the construction and the key assignment are visually separate concerns. The intent is clearer.

No signatureKey constructor → the same `withKey` utility handles both the interpreter's runtime construction and the transpiler's code generation. One mechanism instead of two.

The equals/hashCode/toString implementations also simplified. The plan put them on `BaseTuple` using `get(int)` loops instead of per-arity generated methods. That was a plan decision, not a forced adaptation — but it follows the same principle. The base class provides behaviour; the generated classes provide typed access. Each does one thing.

## The diamond detail

One more collision, smaller but instructive. JavaParser's `ObjectCreationExpr` generates `new Tuple2(a, b)` without the diamond operator. Java treats this as a raw type — `getA()` returns `Object`, not `A`. The transpiler was generating compilable code that silently lost type information. The destructuring tests caught it: `var (a, b) = (10, 20); return a + b;` compiled but produced `Object + Object`, which javac rejects.

The fix was `type.setTypeArguments(new NodeList<>())` — an empty type argument list that prints as `<>`. One line, but it separates "inferred generic types" from "no generic types at all." A distinction that matters exactly when `var` meets a constructor call.

## The numbers

Three template files replace eight hand-written source files and generate thirty-two types: Tuple1–8, Function1–8, Consumer1–8, Predicate1–8. The functional types came from two templates with zero friction — `@PermuteVar` cross-products produced all sixteen Consumer/Predicate interfaces from a single source file.

The net change is a reduction of 155 lines. That number will grow as the generated types gain methods — `get(String)` for OOPath named access, `as(T...)` for projection — without touching the templates.
