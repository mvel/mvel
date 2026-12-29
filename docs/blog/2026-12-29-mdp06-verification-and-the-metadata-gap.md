---
layout: post
title: "Verification and the Metadata Gap"
date: 2026-12-29
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bytecode, testing, parity, annotations, generics]
---

# Verification and the Metadata Gap

The bytecode backend has been landing features at speed — sealed types, records, enum bodies, member types. Each feature got its own tests when it went in. What was missing was cross-cutting verification: does the bytecode backend produce the same observable results as javac when multiple features combine across files?

The answer turns out to be yes for runtime behavior and no for metadata. The gap is consistent, clearly scoped, and worth understanding.

## Cross-File Verification

I wrote six parity tests covering features that span multiple `.mvel` files: explicit imports across packages, wildcard imports, generic classes with diamond inference, interface implementation with `instanceof` and polymorphic dispatch, enums with custom methods, and circular generic type bounds. Each test compiles the same project through both backends and verifies identical runtime behavior via reflection — instantiation, method dispatch, return values.

![Parity test flow](images/2026-12-29-parity-test-flow.svg)

All six pass. The bytecode backend handles cross-file type resolution, cross-package imports, and circular dependencies identically to javac. A `Crate<T>` defined in one file can be used as `Crate<String>` in another. A `Truck` implementing `Vehicle` from a separate file passes `instanceof Vehicle`. An enum with custom methods in one file has those methods callable from another. None of this was surprising — the type solver and class hierarchy are shared infrastructure — but now it's verified rather than assumed.

## The Metadata Gap

The generics test exposed the first crack. `Crate<T>` compiled by javac reports one type parameter via `Class.getTypeParameters()`. The same class compiled by the bytecode backend reports zero. The generic type parameter information — the `Signature` attribute in the class file — is not emitted.

Annotations were worse. I put `@Deprecated` on a class, a field, a method, and a parameter. Javac preserves all four — `Class.getAnnotation(Deprecated.class)` returns the annotation, `Method.getParameterAnnotations()` returns the parameter annotation. The bytecode backend preserves none. The IR model — `Ir.ClassDef`, `Ir.MethodDef`, `Ir.FieldDef` — has no annotation representation at all. Annotations are silently dropped during IR construction.

![Metadata gap](images/2026-12-29-metadata-gap.svg)

The gap is clean: runtime behavior is identical, metadata is absent. Source-retention annotations (`@Override`, `@SuppressWarnings`) are correctly absent from both backends — that's not a gap, that's the spec. The gap is specifically `RUNTIME`-retention annotations and generic signatures.

This matters for frameworks. Jackson reads `@JsonProperty`. CDI reads `@Inject`. Spring reads `@Autowired`. JPA reads `@Entity`. Any framework that inspects annotations via reflection will see raw, unannotated classes from the bytecode backend. In `prefer` mode this is silent — the class compiles directly with no fallback, no warning, and no annotations.

## The Require-Mode IT

A side discovery from wiring up the negative integration test for the maven plugin's `require` backend mode. The issue said to use "enum constants with class bodies" as the unsupported construct — but those compile directly now. I needed something the bytecode backend still falls back on.

Annotations on top-level class members compile fine — the annotation check only fires for classes declared inside method bodies (`isInMethod=true`). An anonymous inner class with `@Deprecated` on its method triggers the fallback. The distinction is deliberate: top-level classes can silently drop annotations and still produce working bytecode; anonymous classes inside methods are part of a method's control flow, and annotation handling there is more constrained.

The IT now verifies the full `runRequireBackend` code path: the build fails, the error message names both the unsupported construct and the source file, and no class files are produced.

## What This Opens

Two issues filed: #784 for generic signatures, #785 for annotations. The annotation fix needs three things — annotation fields in the IR model, capture in `IrBuilder`, and emission in `IrEmitter` via ASM's `visitAnnotation()`. The generic signature fix is similar — the `Signature` attribute needs to be computed and emitted. Both are additive: the existing bytecode is correct, it's just missing metadata attributes.

The parity test pattern proved its worth here. Without tests that assert against both backends in the same method, the metadata gap would have stayed invisible — the bytecode backend would have continued reporting "all units compiled directly" with no indication that the output was incomplete.

Refs #776, #768, #773
