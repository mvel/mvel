---
layout: post
title: "The Bytecode Backend Was Already There"
date: 2026-12-28
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [mvel3, bytecode, asm, ir, generics, signatures, file-mode]
---

# The Bytecode Backend Was Already There

I opened #731 expecting to design a bytecode backend from scratch. The issue title says "Direct-to-bytecode backend: JavaParser AST → typed IR → ASM" and the description reads like a greenfield spec — IR design, attribution phase, ASM emitter, the works.

Then Claude explored the codebase.

## 11,347 lines already written

The `org.mvel3.bytecode` package has a full typed IR (`Ir.java`, 715 lines), a 5,837-line `IrBuilder` that walks the JavaParser AST with the symbol solver attached, a 1,193-line `IrEmitter` that turns IR into class files via ASM, and a dozen supporting classes for type promotion, overload resolution, diamond inference, flow analysis, and constant folding. It's wired into the expression compile path with three modes — `off` (default), `prefer`, and `require` — and a statistics tracker that counts how many units went which way.

The existing spec at `docs/specs/issue-731-direct-bytecode-backend/2026-12-26-direct-bytecode-backend-design.md` documents all of it: the IR design, the fallback rule, the validation checks, measured coverage, compile speed benchmarks, and CI integration. The coverage number: 98.4% of the test suite's 1,988 compilation units compile directly without javac. The JVM refused none of them.

The issue as written conflates two things: the backend (which exists and works) and its extension to file-mode `.mvel` compilation (which doesn't exist at all). Once I saw the coverage number, the design question changed completely.

## The actual gap: file-mode

The backend handles expression-mode evaluators — single generated classes with an `eval()` method, compiled by `MVELCompiler`, loaded via `ClassManager` as hidden classes. Nobody compiles against them. No signatures needed. No cross-unit references. One class in, one class out.

File-mode is different. The Maven plugin (#736) compiles entire `.mvel` source files — user-authored classes with methods, fields, constructors, generics, inheritance. Other code compiles against them. They reference each other across files. They need correct `Signature` attributes so reflection shows their type parameters, and they need `ClassHierarchy` to know about classes that aren't loaded yet.

![Three-phase compilation pipeline](images/2026-12-28-bytecode-backend-pipeline.svg)

The design is a three-phase `BytecodeBackend` alongside the existing `TranspileBackend`: register all signatures in `ClassHierarchy` (phase 1), build IR per unit with cross-unit resolution (phase 2), emit class files (phase 3). Units that throw `UnsupportedConstructException` fall back to `TranspileBackend` per-unit, exactly as expression-mode does.

## What we built: the foundation

Four pieces that the `BytecodeBackend` class will sit on top of.

**Bounded type parameters in signatures.** The existing `Signatures.parameters()` hardcoded every type parameter as `<T:Ljava/lang/Object;>` — no bounds. Any class with `<T extends Comparable<T>>` threw `UnsupportedConstructException`. I added `parametersWithBounds()` which reads the actual bounds from the JavaParser AST and builds JVM spec §4.7.9.1 compliant signature strings. Removed the `isInMethod` guard on field signatures and the `current.outer != null` guard on method signatures, so both populate for all classes — harmless for expression-mode hidden classes, required for file-mode APIs.

**ClassHierarchy.registerUnit.** The existing `register(name, super, isInterface)` knows a class exists but nothing about its interfaces. For file-mode, where Class A implements Interface B from a different `.mvel` file, `isSubtype()` needs to walk the interface hierarchy of registered-but-not-yet-loaded classes. `registerUnit()` takes a `ClassInfo` record with access flags, superclass, interfaces, and class-level signature. The `isSubtype()` extension walks `pendingInterfaces` recursively.

**Enum IR.** An `Enums.java` class (following the `Records.java` pattern) that generates the synthetic members every enum needs: `$VALUES`, `values()`, `valueOf()`, and the `<clinit>` that creates each constant. The `localEnum()` method in `IrBuilder` handles `LocalEnumDeclarationStmt` nodes, sets up the class structure with `ACC_ENUM | ACC_FINAL | ACC_SUPER`, and delegates to `Enums.addSynthetics()`.

**Interface IR.** A `localInterface()` method that handles `ClassOrInterfaceDeclaration` with `isInterface()`. Fixes `declareClass()` to skip `ACC_SUPER` for interfaces (the JVM rejects it), skips constructor generation, and adds `ACC_PUBLIC` to all non-private interface methods.

## The ClassManager surprise

Local enums in expression mode hit a naming mismatch I didn't expect. When `nameClasses()` assigns internal names for classes in a method, it uses javac's convention: `$1Triage` (dollar-one-name). But the evaluator's bytecode references the class as `$Triage` (dollar-name, no number). The class is compiled but can't be loaded at runtime — `NoClassDefFoundError`.

This isn't a backend defect. The same naming mismatch exists with javac — the generated Java source works because javac resolves the reference internally, but `ClassManager` loads the class by a name that doesn't match what the evaluator expects.

For file-mode, this doesn't matter. File-mode enums are top-level types loaded from `.class` files on the classpath. No `ClassManager` naming game. The `localEnum()` method declines local enums for now — the IR infrastructure is there for `build()` to call when file-mode `BytecodeBackend` is wired up.

## What's next

Two batches remain: `BytecodeBackend` itself (the three-phase compiler class with per-unit fallback) and Maven plugin integration (the `<backend>` parameter with `javac`/`prefer`/`require` values). The foundation from this session — signatures, hierarchy, enums, interfaces — is what `BytecodeBackend` calls in its phase 2. The handoff is clean: pick up the plan at Batch 3.
