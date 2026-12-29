---
layout: post
title: "Sealed Types in the Bytecode Backend"
date: 2026-12-29
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bytecode, sealed-classes, java17, irbuilder]
---

# Sealed Types in the Bytecode Backend

The bytecode backend had been explicitly rejecting sealed types — `IrBuilder.localClass()` threw `unsupported("a sealed type")` the moment it saw a non-empty `getPermittedTypes()`. Sealed classes and interfaces are a Java 17 feature, and there's no reason the IR can't represent them. The JVM's model is simpler than the source-level syntax suggests.

There is no `ACC_SEALED` bytecode flag. The JVM identifies a sealed type entirely by the presence of the `PermittedSubclasses` class file attribute — a list of internal names of the types that are allowed to extend it. `sealed` and `non-sealed` are source-level modifiers only; both map to zero in the access flags. `non-sealed` has no bytecode representation at all — it just means "this subclass doesn't restrict its own children."

The implementation touches six sites in `IrBuilder` — `buildClass`, `buildInterface`, `localClass`, `localInterface`, `memberClass`, `memberInterface` — each calling a new `permittedSubclasses()` helper that populates `Ir.ClassDef.permittedSubclasses`. The emitter calls `ClassWriter.visitPermittedSubclass()` for each entry. `ClassRules.modifiers()` needed updating too — it was rejecting any modifier that mapped to access flag 0, which caught `SEALED` and `NON_SEALED` as unknown modifiers.

The interesting part was local sealed types. The `permits` clause on a sealed interface forward-references its subtypes — `sealed interface Shape permits Circle, Square` names `Circle` and `Square` before they're declared. The bytecode backend processes local declarations sequentially, and its `declaredByNow` guard rejects references to classes that haven't been built yet. The fix was to bypass `resolve()` (which triggers that guard) and resolve permitted types directly through the type solver, then read the JVM internal name that `nameClasses()` has already assigned. The type solver sees the full AST, so forward references resolve without trouble.

An unexpected result: javac declines local sealed types in MVEL's expression context, but the bytecode backend compiles them successfully. The backend now handles a valid Java 17 construct that MVEL's javac path can't reach in expression mode.

Refs #774
