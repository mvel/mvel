---
layout: post
title: "The Type Erasure Wall"
date: 2026-12-07
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, transpiler, generics, lambda, type-inference]
series: issue-558-lambda-type-inference
---

# The Type Erasure Wall

MVEL3's compiled mode transpiles expressions into Java source, compiles them in-memory via javac, and runs the bytecode. Every lambda test in the suite had been skipping compiled mode since the beginning — 39 tests marked "compiled path cannot resolve lambda param types in map context yet." The reason touches something fundamental about how Java's type system works at runtime.

When a user writes `list.stream().map(x -> x.toUpperCase()).toList()` and passes `list` as a `Map<String, Object>` entry, the transpiler generates `List list = (List) map.get("list")`. Raw `List`. No generics. The type solver sees `Stream<Object>`, can't infer that `x` is a `String`, and javac rejects `x.toUpperCase()` because `Object` doesn't have that method.

The root cause is type erasure. `List.of("hello", "world")` is a `List<String>` at compile time but a raw `ImmutableCollections$ListN` at runtime. `getTypeMap()` calls `publicType(value.getClass())` and gets `List` — the generic parameter is gone.

![Lambda type inference before and after](images/lambda-type-inference-pipeline.svg)

## Three Fixes, Not One

The fix required changes at three levels of the pipeline.

**Runtime generic inference.** A new `inferGenerics()` method in `MVEL.java` samples the first element of a collection to recover the erased type parameter. `List.of("hello")` → first element is `String` → type becomes `Type(List.class, "<String>")`. The generated code becomes `List<String> list = (List<String>) map.get("list")`, and the type solver can now trace `Stream<String>` through the method chain to resolve lambda parameter types.

I deliberately skipped Map inference. Maps used as MVEL context variables are almost always `Map<String, Object>` — heterogeneous values. Inferring `<String, Integer>` from the first entry would produce wrong casts for string values deeper in the map. Collections are homogeneous by convention; maps aren't.

**Lambda-aware rewriting.** `MVELToJavaRewriter` had no knowledge of lambda expressions. Its `NameExpr` case rewrites variable names to map/pojo accesses — `x` becomes `(String) map.get("x")`. Inside a lambda body, `x` is a lambda parameter, not a map variable. We added a `LambdaExpr` case that pushes parameter names onto `declaredVars` before recursing, then pops them after. The same fix went into `VariableAnalyser`, which determines which map variables need extraction — without lambda awareness, it would extract `x` from the map even when `x` is shadowed by a lambda parameter, producing a "variable already defined" compilation error.

**Block semicolon detection.** `containsBlockSemicolon()` scans expressions for semicolons to decide between expression mode and block mode. `list.stream().map(x -> { return x + 1; }).toList()` contains a semicolon inside the lambda body — but the expression itself is not a block. We added parenthesis depth tracking: semicolons inside parenthesised method arguments don't trigger block mode.

## What Passes, What Doesn't

24 of the 39 previously-skipped tests now run in compiled mode: expression lambdas, most block-body lambdas, bound and static method references, typed lambda parameters, and variable capture across lambda boundaries.

15 tests remain skipped, falling into four categories that are genuinely different problems:

- **Void forEach return** — `list.forEach(x -> result.add(...))` generates void, but the evaluator template expects an Object return
- **Overloaded method references** — `String::toUpperCase` has two overloads and the javaparser-mvel fork's solver can't disambiguate
- **Lambda body type resolution** — if/else branches inside lambda bodies trigger an NPE in the coercer
- **Implicit variable creation** — `y = x * 2` inside a lambda creates an undeclared variable that the transpiler doesn't handle

Each of these is a transpiler limitation independent of type inference.

## The Design Decision That Paid Off

I chose to rely on JavaParser's built-in symbol solver for lambda parameter type resolution rather than building custom inference. The solver already knows that `Stream<String>.map()` takes a `Function<? super String, ? extends R>`, and can infer `x` is `String`. The only prerequisite was getting correct generics onto the variable declarations — which is exactly what `inferGenerics()` does.

The alternative was walking the method call chain manually (`list.stream().map(...)`) and propagating types through each step. That would have been fragile and would have duplicated capability the solver already has. The solver handles arbitrarily complex chains, type bounds, wildcards, and functional interface inference. All we needed to do was feed it correct input.
