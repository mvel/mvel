---
layout: post
title: "The Maven Plugin and the IR Question"
date: 2026-12-28
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, maven-plugin, ir, compiler-architecture, brainstorming]
series: issue-736-mvel3-maven-plugin
---

# The Maven Plugin and the IR Question

I started #736 expecting straightforward plumbing — wrap the existing `mvel3-compiler` pipeline in a Maven plugin, bind to `compile` and `test-compile`, write `.class` files to `target/classes/`. Two Mojos, some classpath wiring, done.

The interesting part turned out to be what we found on the way there.

## The interpreter doesn't use the front-end

The brainstorming session for the plugin's mode configuration forced a question: should the plugin expose interpreted mode alongside transpile and bytecode? I looked at `MvelFileInterpreter` (#735) to assess readiness, and what Claude showed me was worse than expected.

The file-mode interpreter takes a `ProjectCompilationResult` as input — the front-end's fully parsed, type-resolved output — and ignores it. It re-reads `.mvel` files from disk, re-parses them through raw ANTLR, creates `InterpretedClass` instances with no type resolution, and dispatches every method call via `Method.invoke()`. The front-end did all the work. The interpreter throws it away.

This isn't just architecturally wrong. It's slow. Every method dispatch goes through Java reflection. Every field access is unresolved. There's no caching — no `MethodHandle`s, no pre-resolved types, no attribution. For LLM code execution (the interpreter's primary use case), this overhead dwarfs any per-expression benefit.

![IR as the shared foundation for all backends](images/ir-foundation.svg)

## IR as the shared foundation

The bytecode backend (#731) already introduced a typed IR — an intermediate representation where every expression has a JVM type, every call is owner+name+descriptor, and boxing/unboxing/widening are explicit nodes. The `IrBuilder` does attribution (symbol solver resolution), the `IrEmitter` does code generation. Clean separation.

The question that surfaced: should the IR be the foundation for all backends?

For bytecode, it already is. For the interpreter, it should be — walk fully-typed IR nodes instead of unresolved AST nodes, with cached `MethodHandle`s instead of `Method.invoke()`. The resolution work isn't optional anyway; the interpreter just does it badly at eval time instead of properly at build time. With symbol resolver caching (being added in a separate session), the attribution step adds no meaningful overhead.

The transpile path is the natural odd one out. It goes to Java source text for javac, so it operates at the JavaParser AST level — below the IR's resolution. That's fine. It's the proven, complete path, and it serves as the fallback.

## What the plugin actually ships

Six design decisions fell out of the brainstorming:

1. **Transpile + bytecode only.** No interpreted mode until the IR-based interpreter lands (#763).
2. **Transpile as default.** Proven, complete, no coverage gaps.
3. **Fail fast in bytecode mode.** If `BytecodeCompiler` can't handle a construct, the build fails with an actionable error. No silent fallback to transpile — that would mask exactly the coverage gaps we need to find.
4. **Full schema support.** `JacksonSchemaAdapter` wired from day one. Schema types are central to the file-mode value proposition.
5. **URLClassLoader from Maven classpath.** Standard pattern — Kotlin and Groovy plugins do the same.
6. **Module in the existing multi-module build.** Alpha stage, APIs still changing, same-repo keeps things in sync.

![Maven plugin pipeline showing which backends are working and which are deferred](images/maven-plugin-pipeline.svg)

## Two real gaps

The implementation surfaced two gaps that brainstorming didn't predict:

**TranspileBackend's classloader was hardcoded.** `KieMemoryCompiler.compileNoLoad()` was using `getClass().getClassLoader()` — the plugin's own classloader — instead of the project's. When a `.mvel` file imported a Java class from the project's `src/main/java/`, the in-memory javac couldn't see it. The fix: a new `TranspileBackend.compile(result, classLoader)` overload. The old single-arg method delegates to it with the default classloader for backward compatibility.

**BytecodeCompiler doesn't support file-mode.** The `IrBuilder` creates a `ClassHierarchy` from the provided `ClassLoader`, which only knows about Java classpath types. File-mode has cross-file types registered in `MvelSourceTypeSolver` that the `ClassLoader` can't see. The bytecode backend needs `ClassHierarchy` integration with `MvelTypeSolver` before it can compile file-mode `.mvel` classes (#764). For now, bytecode mode in the plugin fails fast with a clear message — which is exactly what D3 specified.

## The collision that wasn't detected

The DX test batch exposed a gap: if a `.mvel` file and a `.schema.json` file define the same fully-qualified name, the pipeline silently overwrites the schema companion with the `.mvel` class. `MvelSourceDiscovery` tracked schema-schema collisions but never cross-checked against `.mvel` FQNs. The fix is three lines of detection and a cross-check method. Same-FQN `.mvel` files across source roots get the same treatment.

The more interesting fix was upstream: `MvelProjectCompiler.compile()` proceeded to two-pass compilation even when discovery had reported errors. With a collision diagnostic, the compiler would attempt to compile the colliding `.mvel` file anyway, potentially producing secondary errors that obscured the root cause. An early-exit on discovery errors is the right pattern.

## Where this leaves things

Thirteen integration tests now verify the plugin pipeline: source discovery, compilation, SMAP injection, stack trace mapping, error positions, cross-file references, mixed Java/MVEL, custom source roots, test-compile goal, multi-source-root resolution, duplicate type detection, and the bytecode fail-fast and no-sources-skip cases.

Backend parity parameterisation (running each fixture in both transpile and bytecode modes) is blocked — the bytecode backend can't compile file-mode `.mvel` classes, failing with "unresolved ClassOrInterfaceDeclaration". That's #731's work, not the plugin's. When it lands, parity becomes a configuration change in the invoker, not new test code.

Two things remain on the deferred list: the IR-based interpreter (#763) that unblocks interpreted mode, and the `BytecodeCompiler` file-mode integration (#764) that unblocks bytecode mode. The plugin's architecture handles both when they arrive — `AbstractMvelMojo.runBackend()` dispatches by mode string, and each backend produces the same `Map<String, byte[]>`.
