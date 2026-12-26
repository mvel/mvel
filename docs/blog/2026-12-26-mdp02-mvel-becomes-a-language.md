---
layout: post
title: "MVEL Becomes a Language"
date: 2026-12-26
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, compiler, file-mode, design, schema]
series: issue-619-mvel-file-support
---

# MVEL Becomes a Language

I've been thinking about #619 — whole-file `.mvel` compilation — for months. The issue sat in the queue behind a wall of infrastructure work: trait proxying, shadow architecture, OOPath, imperfect reasoning, collection types. All prerequisites. Today I finally got to design what MVEL3 looks like when it stops being an expression evaluator and starts being a language.

The central design principle came into focus quickly: **MVEL is a language, not a transpiler.** The developer experience must be MVEL-native. Errors reference `.mvel` files. Debuggers show `.mvel` source. Stack traces name `.mvel` classes. The fact that the transpile backend generates Java source as an intermediate step is a compiler implementation detail — invisible to the user, like JVM bytecode is invisible when debugging Kotlin.

## Three Backends, One Front-End

The architecture splits cleanly into a shared front-end and pluggable backends.

![MVEL compiler architecture — shared front-end with three pluggable backends](images/619-compiler-architecture.svg)

The front-end does everything that makes MVEL a language: parsing, schema discovery, type resolution, semantic analysis, source position tracking. Backends are emission strategies — they consume fully resolved ASTs and produce executable output.

Three compilation paths, each serving a different deployment:

1. **Transpile-to-Java** — the workhorse. Leverages javac for type checking and JIT optimisation. This is the current architecture, extended from single expressions to full files.

2. **Interpreter** — executes MVEL directly without javac. Not a development convenience. This is a production deployment mode for LLM sandboxing: generated MVEL code runs in a controlled environment with `ClassFilter` providing defense-in-depth.

3. **Direct-to-bytecode** — eliminates the Java intermediate entirely. A JavaParser AST to bytecode emitter via ASM. Designed for in the architecture, built later. Worth noting as a standalone project idea — a general-purpose JavaParser-to-bytecode compiler would be useful well beyond MVEL3.

Full backend parity is non-negotiable. All three backends handle the same syntax — classes, methods, fields, imports, everything. Code tested compiled works identically when interpreted in a sandbox.

## Schema Types as Full Citizens

The most interesting design decision: how JSON/YAML schemas become types in `.mvel` code.

I wanted schema types resolved natively by the MVEL compiler — no user-visible code generation. A custom `MvelTypeSolver` resolves schema types from `TypeDescriptor`s during symbol resolution, alongside Java classpath types and types from other `.mvel` files. The developer writes `Employee emp = loadData("file.json")` and the compiler knows `Employee` from a schema file, with full property access and type checking.

My initial instinct was that schema types would have limitations — you couldn't `extends` a schema type in compiled mode because javac needs a real class to extend. I was wrong. The transpile backend can generate internal companion interfaces as compiler artifacts (in-memory, never on disk), making `extends SchemaType` work. The interpreter handles it natively. No limitations at all — schema types are full citizens of the type system.

This matters because MVEL3's trait system already handles typed access over untyped data (Maps, JSON nodes). Schemas define the data model. `.mvel` files define behaviour. Some types come from schemas, some from `.java` classes, some from other `.mvel` files. The `MvelTypeSolver` resolves all three uniformly.

## Not GWT

The "not GWT" requirement shaped most of the DX design. GWT's failure mode was well-known: javac errors referencing generated Java the developer never wrote. No source mapping. Debugging in the generated layer. The abstraction constantly leaking.

The fix is a `SourcePositionMap` built during transpilation. A position-tracking printer records which `.mvel` source line produced each generated Java line. Three consumers:

- **Error mapping** — when javac emits a diagnostic at generated Java line N, map back to `.mvel` line M. The user never sees generated file names.
- **JSR-45 SMAP** — the SourceDebugExtension bytecode attribute that lets debuggers show non-Java source. Injected via ASM after javac compilation. Debuggers show `PayrollService.mvel` when stepping, not `GeneratorEvaluator__xyz.java`.
- **Stack trace sanitization** — `MvelStackTraceUtils.sanitize()` rewrites StackTraceElements to reference `.mvel` files and mapped line numbers.

The interpreter doesn't need any of this. It walks the AST directly — errors, debugging, and stack traces are natively `.mvel`-referenced.

## First Implementation Steps

I landed Batch 1 of the implementation today — the core type changes in `mvel3-core` that everything else builds on:

- `SchemaAdapter.fromSource()` now takes a caller-provided FQN parameter. The type name comes from the filesystem path (for source-root schemas) or the `title` field (for JAR-packaged schemas), not from the schema's internal naming. JSON primitive types map to FQN: `"string"` becomes `"java.lang.String"`, not `"String"`.

- `MetaModel.linkJavaType()` associates a companion `Class<?>` with a `TypeDescriptor` after compilation. Schema-only types are registered with `javaType=null` during discovery; after companion interfaces are compiled and loaded, `linkJavaType()` atomically replaces the descriptor.

- `ClassManager.defineNamedClasses()` loads multi-class file-mode output via a shared `ByteArrayClassLoader`. The existing `defineHiddenClass()` path produces anonymous classes that can't cross-reference by FQN — file-mode needs named classes that can see each other.

The `mvel3-compiler` module is scaffolded. Next session starts on the custom type resolution chain — `SchemaTypeDeclaration` implementing JavaParser's `ResolvedReferenceTypeDeclaration` backed by `TypeDescriptor`. That's where the real complexity lives.

The design feels right. Schema types as full citizens, three backends with parity, source mapping that makes the Java layer invisible. MVEL3 becomes a language you write `.mvel` files in, not a transpiler you feed expressions to.
