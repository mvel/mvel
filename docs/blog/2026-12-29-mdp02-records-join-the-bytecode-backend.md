---
layout: post
title: "Records Join the Bytecode Backend"
date: 2026-12-29
entry_type: note
subtype: diary
projects: [mvel/mvel]
tags: [bytecode, records, java17, compilation]
---

# Records Join the Bytecode Backend

Local records inside methods already worked. Top-level records — the kind you declare in their own `.mvel` file — did not. `IrBuilder.build()` dispatched on `ClassOrInterfaceDeclaration` and `EnumDeclaration`, and everything else hit a `throw unsupported`. Records were everything else.

The fix touches four files across two modules, each filling the same gap at a different layer of the pipeline.

![IrBuilder dispatch before and after](images/record-dispatch-before-after.svg)

## The dispatch

`buildRecord()` follows the `buildClass` pattern rather than reusing `localRecord()`. Local records live inside methods — they have an outer class, a method context, and need captured-variable checking. Top-level records are simpler: set `ACC_RECORD | ACC_FINAL | ACC_SUPER`, point `superName` at `java/lang/Record`, hand the record's parameters to `ClassContext.components`, register in the hierarchy, and delegate to `buildMembers`.

The existing `buildMembers` already handles records — it checks whether `components` is non-null and calls `declareComponents()`, `canonicalConstructor()`, and `Records.addMethods()` to synthesise the accessor methods, `toString`, `equals`, and `hashCode`. All of that machinery was written for local records and carried over without changes.

![buildRecord flow](images/record-build-flow.svg)

## Cross-file resolution

A record in one `.mvel` file referenced from another needs to be resolvable during compilation. `TwoPassCompiler.pass1()` registers class and enum signatures in `MvelSourceTypeSolver` before the main compilation pass. Records were silently skipped — the type solver never saw them, so any cross-file reference failed with an `UnsolvedSymbolException`.

The fix adds a `RecordDeclaration` branch in `pass1()` and a matching `registerSignature` overload in `MvelSourceTypeSolver`. On the resolution side, `tryToSolveType()` wraps the declaration in `JavaParserRecordDeclaration` from the javaparser-mvel fork, giving the symbol solver full type information for the record and its components.

`BytecodeBackend.registerUnit()` needed the same treatment — it pre-registers hierarchy information (access flags, superclass, interfaces) before `IrBuilder` runs. Without a `RecordDeclaration` branch, records defaulted to `access=0` and `superName=java/lang/Object`, which would produce wrong results when a record implements an interface and is referenced cross-file.

## The constructor access fix

A record declared `public` should have a public canonical constructor. The JLS is explicit about this (8.10.4): the implicit canonical constructor has the same access as the record class. `canonicalConstructor()` left the access flags at zero when no compact constructor was written — correct for local records (always package-private) but wrong for top-level public ones.

The fix extracts the access level from the class flags:

```java
def.access = cls.access & (ACC_PUBLIC | ACC_PROTECTED | ACC_PRIVATE);
```

One line, but without it every public record's constructor was unreachable from outside its package.

## What this opens up

Member records — a record declared inside a class — are the natural follow-up (#777). `buildMembers()` currently rejects them, and `nameClasses()` doesn't handle the `Outer$Inner` naming pattern for records. The top-level machinery is in place; member records need the nesting support that classes and enums already have.
