---
layout: post
title: "Brackets That Know What They Are"
date: 2026-12-11
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [grammar, transpiler, arrays, collections, type-inference, graalvm, performance]
series: issue-622-array-type-unified-literal
---

# Brackets That Know What They Are

MVEL3 already has `[a, b, c]` for list literals and `[k:v]` for maps. Java has `new String[]{"a", "b"}` for arrays. The question behind #622 was whether one syntax could serve all three — and what that means for a transpiler that generates Java.

The answer is a context-sensitive literal. `["a", "b"]` on its own is a List. Put `String[]` on the left and it becomes an array. Put `Set<String>` and it becomes a `LinkedHashSet`. The literal doesn't change. The declaration does.

```mvel
var x = ["a", "b"];            // ArrayList — default
String[] x = ["a", "b"];      // new String[]{"a", "b"}
[String] x = ["a", "b"];      // same — [T] is sugar for T[]
Set<String> x = ["a", "b"];   // new LinkedHashSet<>(Arrays.asList("a", "b"))
var[] x = ["a", "b"];         // String[] — element type inferred
```

This is not a new idea. C# 12's collection expressions do the same thing. But the design has real tension in a transpiled language where the parser, visitor, and rewriter are separate stages that don't naturally talk to each other about intent.

## The grammar problem

`[T]` as a type and `[a, b, c]` as an expression both start with `[`. In a `blockStatement`, the parser sees `[` and doesn't know if it's looking at a declaration or an expression.

ANTLR4's ALL(*) parser handles this by looking past `]`. If an identifier follows — it's a type in a declaration. If a semicolon or operator follows — it's a list literal. The content inside the brackets doesn't matter for disambiguation. `[String]` could be a type or a one-element list, but the token *after* `]` resolves it every time.

This meant `[T]` could go directly into the `typeType` rule alongside `classOrInterfaceType`, `primitiveType`, and `tupleType`. No lexer modes, no predicates, no special handling.

```antlr
mvelArrayType
    : '[' typeType ']'
    ;
```

Because `mvelArrayType` accepts `typeType` recursively, multi-dimensional arrays fall out for free. `[int[]]` is `[` + `int[]` + `]` = `int[][]`. Even `[[int]]` works — nested MVEL syntax producing the same `ArrayType(ArrayType(int))`. I'd originally deferred multi-dim to a separate issue, but the grammar makes it unnecessary.

## The rewriter problem

The harder part is the rewriter. The existing code unconditionally converts `ListCreationLiteralExpression` to `new ArrayList(Arrays.asList(...))` before anything else can look at it. By the time the `VariableDeclarationExpr` handler runs, the literal is already gone.

The fix is a guard: check the declared type *before* calling `rewriteNode` on the initializer. If the target is an array, convert the literal directly to `ArrayCreationExpr`. If it's a collection type, wrap in the appropriate constructor. If it's `List` or `var`, fall through to the existing path.

![Unified literal transpilation pipeline](images/622-unified-literal-pipeline.svg)

The guard also walks into ternary branches. `String[] x = cond ? ["a"] : ["b"]` converts each branch independently — the condition is rewritten normally, each branch gets its own `ArrayCreationExpr`. This matters because without it, the ternary produces `ArrayList` in both branches and javac rejects the assignment.

## `var[]` and type inference

`var[]` says "I want an array, infer the element type." The inference uses a common denominator algorithm following JLS primitive widening: `int` + `double` → `double[]`, `String` + `Integer` → `Object[]`, empty → `Object[]`.

The widening graph is a DAG, not a linear chain. `char` widens to `int` but not to `short`. Mix `char` and `byte` and you get `int` — the first common ancestor. The algorithm handles this by tracking widening rank and detecting cross-overs between the `byte→short` and `char` paths.

`var[]` is also the first MVEL3 feature to get a configuration switch. The principle: syntactic sugar that has inherent tension with existing constructs should be opt-out. If `var[]` causes confusion in a codebase, disable it and use `String[]` or `[int]` instead. The explicit alternatives always work.

## `declaredVars` and assignment tracking

Making target-type conversion work for assignments — not just declarations — required migrating `declaredVars` from `Set<String>` to `Map<String, Type>`. Now when the rewriter sees `x = [3, 4]` it can look up that `x` was declared as `int[]` and convert accordingly, rather than producing an `ArrayList`.

The same mechanism extends to collection types. The mapping table covers the standard collection hierarchy:

| Target type | Generated code |
|---|---|
| `T[]` / `[T]` / `var[]` | `new T[] {elements}` |
| `Set<T>` | `new LinkedHashSet<>(Arrays.asList(elements))` |
| `SortedSet<T>` / `NavigableSet<T>` | `new TreeSet<>(Arrays.asList(elements))` |
| `Queue<T>` / `Deque<T>` | `new ArrayDeque<>(Arrays.asList(elements))` |

## Three speed tiers, one language

Implementing #622 got me thinking about where MVEL3 sits relative to Python for LLM scripting. The syntax is getting expressive enough — bracket arrays, tuples, units, ranges, inline casts — but the performance story is what makes it genuinely different. MVEL3 has three execution tiers, and an expression moves between them without changing a single character of source code.

**Interpreted mode** walks the ANTLR4 AST directly via `Mvel3InterpreterVisitor`. No transpilation, no javac, no bytecode. Parse and execute — same model as CPython. This gives you Python-like immediacy: an expression arrives, it runs.

**Compiled mode** transpiles to Java source, compiles via javac, and loads bytecode through `defineHiddenClass`. One-time compilation cost, then JVM-speed execution with C2 JIT optimisation on hot paths. The same `Evaluator<C,W,O>` interface, the same context object — just faster.

**GraalVM native** is the third tier. A GraalVM native image eliminates JVM startup entirely — the MVEL3 runtime starts as a native executable with the interpreter built in. Expressions execute immediately with zero cold-start latency.

![Tiered execution architecture](images/622-tiered-execution.svg)

The interesting architecture is a hybrid: GraalVM native for instant startup with the interpreter, coupled with a standard JVM for tiered compilation of hot expressions. The native image handles the first invocations. In the background, a JVM process transpiles and compiles hot expressions with full access to `defineHiddenClass`, shared heap context (no serialisation), and C2 JIT. Future invocations route to the compiled path.

I looked into whether the entire pipeline could stay in GraalVM native — compiling expressions to shared libraries via `CEntryPoint` and loading them via Panama's `libraryLookup()`. GraalVM supports this: Panama downcalls work in native images since GraalVM 25, and `dlopen` at runtime is not blocked by the closed-world assumption. But `CEntryPoint` functions run in separate Isolates with their own heaps, so sharing context between the core and a compiled expression requires marshalling into an off-heap struct. It works, but it's not zero-cost — you're writing fields to a Panama `Arena` before each call.

The hybrid model avoids this entirely. The JVM has a single shared heap. The compiled expression and the caller's context map live in the same memory space. `VariableAnalyser` already determines at compile time exactly which variables an expression reads — the compiled evaluator accesses them directly, no map lookup needed.

Python has nothing equivalent to this progression. CPython interprets. PyPy JITs. Cython compiles ahead of time. But you can't write one expression and have it transparently move from interpreted to JIT-compiled to native-speed without changing the code or the toolchain. MVEL3 can.

## What this opens up

The target-type-driven rewriting pattern is reusable. Any future syntax that produces a generic AST node but should specialise based on context can follow the same guard-before-rewrite approach. It's also the foundation for how postfix units (#577) could work — `10kg` producing different code depending on what the declaration expects.

The rough edges are documented: method arguments always get List (no target type to drive the conversion), and inline cast is the escape hatch for expression position. These are deliberate scope limits, not oversights. The interpreter doesn't know about `[T]` or `var[]` yet — that's #632, following the established pattern of closing interpreter gaps after the transpiler work lands.
