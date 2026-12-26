---
layout: post
title: "When the Compiler Compiles"
date: 2026-12-26
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, compiler, file-mode, type-resolution, javac]
series: issue-619-mvel-file-support
---

# When the Compiler Compiles

Continues [MVEL Becomes a Language](2026-12-26-mdp02-mvel-becomes-a-language.md).

The design laid out three backends and a shared front-end. Today I built the front-end and proved the transpile backend works end-to-end: a `.mvel` file compiles to bytecode, loads into the JVM, and runs. `Calculator.add(3, 7)` returns `10`. That sentence took eight tasks to earn.

## Making Schema Types Visible to JavaParser

The hardest piece was the type resolution chain. JavaParser's symbol solver needs a `TypeSolver` to resolve type names. MVEL3 has three sources of types: schema types defined in `.schema.json` files, classes defined in other `.mvel` files, and ordinary Java classes on the classpath. All three need to look identical to the solver.

![MvelTypeSolver — three-source type resolution](images/619-type-resolution-chain.svg)

`SchemaTypeDeclaration` is the core of this. It wraps a `TypeDescriptor` — MVEL's schema representation — as JavaParser's `ResolvedReferenceTypeDeclaration`. Each `PropertyDescriptor` becomes both a field and a getter/setter method. The solver sees `Employee.getName()` the same way it sees `String.length()`. Cardinality maps naturally: a `LIST` property becomes `List<T>`, a `SET` becomes `Set<T>`.

The interesting part was inheritance. Schema types can extend other schema types. `SchemaTypeDeclaration.getAllFields()` walks the supertype chain through the `MetaModel`, collecting inherited properties with cycle protection. `isAssignableBy()` checks the ancestor chain — if `Employee` extends `Person`, then `Person` accepts an `Employee`. All of this works without any Java class existing yet. The types are purely structural until companion interfaces are compiled.

## Two Passes for Circular References

`.mvel` files can reference each other. `ServiceA` has a field of type `ServiceB`, and `ServiceB` has a field of type `ServiceA`. A single-pass compiler chokes on whichever file it sees first.

The solution is what every multi-file compiler does: two passes. Pass 1 parses every `.mvel` file and extracts type signatures — class name, field types, method signatures. These get registered in `MvelSourceTypeSolver`. Pass 2 re-parses with the full `MvelTypeSolver` wired into JavaParser's symbol resolver. By the time Pass 2 runs, every type name in the project resolves.

## The One-Line Fix

I expected the transpile backend to be the hard part. The plan called for integrating `MVELToJavaRewriter` — the existing expression-mode rewriter that transforms MVEL-specific AST nodes into standard Java. I assumed the MVEL parser produced AST that javac couldn't compile.

I was half right. The parser produces `DrlNameExpr` for identifiers instead of JavaParser's `NameExpr`. `DrlNameExpr` overrides the visitor's `accept()` method to call `visitExtensionNode()`. JavaParser's default printer doesn't handle extension nodes — so `cu.toString()` prints `return  + ;` instead of `return a + b;`. The variables vanish.

But there's already a printer that handles this: `MVELPrintVisitor`. It knows about `DrlNameExpr` and every other MVEL extension node. The fix was one line:

```java
// Before — default JavaParser printer, loses MVEL nodes
sources.put(fqn, unit.ast().toString());

// After — MVEL-aware printer, renders everything correctly
sources.put(fqn, PrintUtil.printNode(unit.ast()));
```

The rewriter integration I'd planned for wasn't needed. The parser produces correct AST — it just needs the right printer. The lesson: when something doesn't work, check whether you're using the right tool before assuming the tool is broken.

## The Full Pipeline

![File-mode compilation pipeline](images/619-compilation-pipeline.svg)

Discovery scans source roots for `.mvel` and `.schema.json` files. FQN is derived from the filesystem path — `com/example/model/Employee.schema.json` becomes `com.example.model.Employee`. Schema files are topologically sorted so supertypes register before subtypes. Collisions and cycles are caught with diagnostics.

The `MvelProjectCompiler` builder ties it all together:

```java
ProjectCompilationResult result = MvelProjectCompiler.builder()
    .sourceRoot(Path.of("src/main/mvel"))
    .schemaParser(jsonSchemaParser)
    .build()
    .compile();
```

After the front-end, the `TranspileBackend` generates companion Java interfaces from schema `TypeDescriptor`s, prints all compilation units through `MVELPrintVisitor`, compiles via in-memory javac, and hands back bytecode. `ClassManager.defineNamedClasses()` loads everything into a shared classloader so cross-class references resolve.

## What's Left

The DX layer — Batch 5. Source position mapping so javac errors reference `.mvel` line numbers instead of generated Java. JSR-45 SMAP injection so debuggers step through `.mvel` source. Stack trace sanitisation so exceptions name `.mvel` files. The plumbing that makes the compiler invisible.

There's also a gap the code review caught: companion interfaces compile but aren't linked back to the `MetaModel`. `linkJavaType()` exists and works — it was built in Batch 1. It just needs wiring. Filed as #730.

The pipeline is proven. The remaining work is about developer experience — making it feel like MVEL was always a compiled language, not a transpiler with a file mode bolted on.
