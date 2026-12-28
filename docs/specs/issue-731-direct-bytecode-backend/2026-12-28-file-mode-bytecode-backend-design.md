# File-Mode Bytecode Backend

**Issue:** mvel/mvel#731 (extends the existing spec `2026-12-26-direct-bytecode-backend-design.md`)
**Date:** 2026-12-28
**Status:** Design — not built. Extends section 9 of the existing spec into an implementation-level design.

## 1. What this document covers

The existing bytecode backend spec covers expression-mode compilation (single evaluator classes) and
sketches file-mode as a future proposal. This document is the implementation design for that proposal:
a `BytecodeBackend` for `mvel3-compiler` that compiles `.mvel` source files directly to bytecode,
alongside the existing `TranspileBackend`.

## 2. Motivation

The Maven plugin (`mvel3-maven-plugin`, #736) currently uses `TranspileBackend` exclusively: it prints
each `.mvel` compilation unit as Java source, hands all sources to javac, then injects SMAP debug
mappings. This works, but:

- **Line numbers are Java lines**, not MVEL lines. The SMAP stratum maps back, but not all tools
  honour JSR-45. With direct bytecode, `LineNumberTable` entries are MVEL source lines natively.
- **No javac dependency.** File-mode projects don't need `jdk.compiler` at build time for units the
  backend can compile.
- **Build speed.** The expression-mode backend is ~6x faster per unit (spec section 8). File-mode
  units are larger, so the ratio may differ, but no source printing or javac parsing overhead applies.
- **#736 parity.** Batch 5 of the Maven plugin is blocked because the bytecode backend can't compile
  file-mode classes. With a file-mode `BytecodeBackend`, the plugin's integration tests can run in
  `prefer` mode and verify bytecode parity.

## 3. Architecture

```
MvelProjectCompiler.compile()
  → TwoPassCompiler
  → ProjectCompilationResult (List<MvelCompilationUnit>, MetaModel, TypeSolver)
  → BytecodeBackend.compile(ProjectCompilationResult, ClassLoader)
       Phase 1: register all unit signatures in ClassHierarchy
       Phase 2: build IR per unit (IrBuilder, with cross-unit resolution via ClassHierarchy)
       Phase 3: emit class files per unit (IrEmitter)
       Per-unit fallback: UnsupportedConstructException → TranspileBackend for that unit
  → Result (Map<String, byte[]>, per-unit diagnostics, coverage stats)
```

### 3.1 BytecodeBackend

New class in `org.mvel3.compiler.backend`, peer to `TranspileBackend`.

```java
public class BytecodeBackend {

    public Result compile(ProjectCompilationResult frontEnd, ClassLoader classLoader) { ... }

    public record Result(
        Map<String, byte[]> bytecode,
        Set<String> companionFqns,
        List<MvelDiagnostic> diagnostics,
        DirectBytecode.Statistics stats
    ) {
        public boolean hasErrors() { ... }
    }
}
```

**Input:** `ProjectCompilationResult` — the same object `TranspileBackend` receives. Contains
`MvelCompilationUnit` records (`.mvel` file path, package name, rewritten JavaParser AST, referenced
schema types) and the `MetaModel` for companion generation.

**Output:** `Result` with class files by binary name, companion FQNs, diagnostics, and coverage
statistics.

### 3.2 Three-phase compilation

**Phase 1 — Register signatures.** For each `MvelCompilationUnit`, walk the top-level type
declarations and register them in `ClassHierarchy`: binary name, superclass, interfaces, field
descriptors, method descriptors, and generic signatures. This makes cross-unit references resolvable
before any IR is built.

Schema-type companions are generated as JavaParser ASTs (via `CompanionGenerator`) and registered too.

**Phase 2 — Build IR.** For each unit, call `IrBuilder.build()` on the solvable copy (as
`BytecodeCompiler.solvable()` does today). The symbol solver resolves names; `ClassHierarchy` answers
subtype questions about both classloader types and registered file-mode types.

If `IrBuilder` throws `UnsupportedConstructException`, record the reason and queue the unit for
fallback.

**Phase 3 — Emit.** For each successfully built IR, call `IrEmitter.emit()` to produce the class
file. Schema-type companions are also emitted.

**Fallback.** Units that failed phase 2 are compiled by `TranspileBackend`. Their Java source is
printed, compiled by javac, and SMAP is injected. The result is merged into the output alongside
direct-bytecode class files. Companion classes shared between direct and fallback units are
generated once.

### 3.3 ClassHierarchy extensions

`ClassHierarchy` currently loads class information from the classloader. For file-mode, it needs to
also know about classes not yet loaded — those being compiled in the same project.

Add `registerUnit(String binaryName, ClassInfo info)` where `ClassInfo` carries:
- superclass binary name
- interface binary names
- field names, descriptors, and generic signatures
- method names, descriptors, and generic signatures
- class-level generic signature
- access flags
- whether it's an enum, interface, or record

This information is extracted from the `CompilationUnit` AST before IR building begins. The existing
`register(String, String, String[])` method already exists for simpler cases; the new method extends
it.

### 3.4 Companion classes

Schema-type companions (generated from `MetaModel` / `TypeDescriptor`) are JavaParser ASTs. They go
through the same `IrBuilder` → `IrEmitter` path. If a companion fails the IR builder (unlikely —
companions are simple getter/setter classes), it falls back to the transpile path.

## 4. Generic Signature attributes

### 4.1 Why they're needed

Expression evaluators are hidden classes — nothing compiles against them. File-mode classes are APIs:
other `.mvel` files, Java files, or test code may reference them. Without `Signature` attributes:

- `javac` compiling against a `.mvel`-produced class sees raw types and cannot infer generics.
- Reflection APIs (`Method.getGenericReturnType()`, `Class.getTypeParameters()`) return raw types.
- Frameworks that inspect generic type parameters (Jackson, CDI, etc.) get `Object`.

### 4.2 What to emit

Three `Signature` attributes:

1. **Class signature** — type parameters and generic supertype/interfaces.
   `class Pair<A, B> extends AbstractPair<A, B> implements Serializable`
   → `<A:Ljava/lang/Object;B:Ljava/lang/Object;>Lcom/example/AbstractPair<TA;TB;>;Ljava/io/Serializable;`

2. **Method signature** — method-level type parameters, generic parameter types, return type, throws.
   `<T extends Comparable<T>> List<T> sort(Collection<T> c)`
   → `<T::Ljava/lang/Comparable<TT;>;>(Ljava/util/Collection<TT;>;)Ljava/util/List<TT;>;`

3. **Field signature** — when the field's type uses a type parameter.
   `List<T> items` → `Ljava/util/List<TT;>;`

### 4.3 Where to build them

The `Signatures` class in `org.mvel3.bytecode` already handles some cases. Extend it to:

1. **Extract generic info from the JavaParser AST.** Type parameters, bounds, and usages are on the
   AST nodes (`ClassOrInterfaceDeclaration.getTypeParameters()`, `MethodDeclaration.getTypeParameters()`,
   `FieldDeclaration`). The symbol solver's `ResolvedType` provides the qualified names.

2. **Build JVM signature strings** per the JVM spec §4.7.9.1. The erased descriptor comes from
   `IrBuilder` as today; the `Signature` attribute adds the generic information on top.

3. **Populate `Ir.ClassDef.signature`, `Ir.MethodDef.signature`, `Ir.FieldDef.signature`.** These
   fields already exist but are null for expression mode. `IrEmitter` already passes them to ASM's
   `cw.visit()`, `cw.visitMethod()`, `cw.visitField()` — no emitter change needed.

The builder extracts signatures during class construction (phase 2). For registered-but-not-yet-built
units (cross-unit references), signatures are extracted in phase 1 registration.

## 5. Top-level declaration support

### 5.1 Enums

Enums in file-mode `.mvel` files are top-level declarations. `IrBuilder` currently handles them only
as local classes in a method (which is in `left-to-javac.txt`).

A Java enum compiles to:
- A class extending `java.lang.Enum<E>`, marked `ACC_ENUM | ACC_FINAL | ACC_SUPER`.
- One `static final` field per constant, of the enum type.
- A private `static final` `$VALUES` array field.
- A `private <init>(String, int)` constructor (or more parameters for constants with arguments).
- `public static E[] values()` — returns `$VALUES.clone()`.
- `public static E valueOf(String)` — calls `Enum.valueOf(E.class, name)`.
- `<clinit>` — creates each constant, fills `$VALUES`.

The IrBuilder already handles fields, constructors, `<clinit>`, and static methods. Enum support
adds:
- Recognition of `EnumDeclaration` AST nodes (not currently visited).
- Synthetic `$VALUES` field and `values()`/`valueOf()` method generation.
- Constant initialisation in `<clinit>`.
- Enum constants with class bodies (anonymous subclasses) if present.

### 5.2 Interfaces

Interfaces are simpler than classes:
- Marked `ACC_INTERFACE | ACC_ABSTRACT`.
- Abstract methods (no body).
- Default methods (with body, marked `ACC_PUBLIC`).
- Static methods.
- `static final` fields (constants).

The IrBuilder already handles methods and fields. Interface support adds:
- Recognition of `ClassOrInterfaceDeclaration` with `isInterface() == true`.
- Correct access flags (all methods implicitly public).
- Default method marker.

### 5.3 Static nested classes

A static nested class is a top-level class that happens to be declared inside another. The class file
has an `InnerClasses` attribute linking it to its outer class, plus `NestHost`/`NestMembers`
attributes for access.

The IrBuilder already handles local classes and anonymous classes with inner/outer attributes. Static
nested classes add:
- The inner class has a named simple name (not null, unlike anonymous classes).
- The inner class does not capture an outer `this`.
- `InnerClasses` entries on both the outer and inner class.

## 6. Maven plugin integration

### 6.1 Backend selection

Add a `<backend>` parameter to the Mojo:

```xml
<configuration>
    <backend>prefer</backend>
</configuration>
```

Values: `javac` (default), `prefer`, `require`. Semantics match `DirectBytecode.Mode`:
- `javac` — all units go through `TranspileBackend`.
- `prefer` — `BytecodeBackend` first, `TranspileBackend` per-unit fallback.
- `require` — `BytecodeBackend` only; unsupported construct is a build failure.

### 6.2 Fallback reporting

When `backend=prefer`, the build log shows:
- Summary: "N of M units compiled directly; K fell back to javac".
- Per-fallback warning: "unit Foo.mvel fell back to javac: <reason>".
- If `-Dmvel3.bytecode.report=<file>`, the full report is written.

### 6.3 Fallback report file

Add a `<fallbackReport>` parameter (default: `target/mvel3/fallback.txt`). Lists each fallback unit
with its reason. Same format as the expression-mode report.

## 7. Testing strategy

### 7.1 Oracle: same output as TranspileBackend

The primary test is equivalence: for each `.mvel` file, the classes produced by `BytecodeBackend`
must have the same observable behaviour as those from `TranspileBackend`. "Observable" means: method
return values, side effects, exceptions thrown, and generic type information visible via reflection.

### 7.2 Existing test infrastructure

- The Maven plugin's 13 integration tests (mvel-sugar, stack-trace, multi-source-root, etc.) can be
  parameterised to run with `<backend>prefer</backend>` and `<backend>require</backend>`.
- `SameAsJavacTest` already compares expression-mode bytecode with javac output.
- `RandomProgramsTest` generates expression-mode programs.

### 7.3 New tests needed

1. **BytecodeBackendTest** — unit tests for `BytecodeBackend.compile()` with hand-crafted
   `ProjectCompilationResult` inputs: single class, multiple classes with cross-references, classes
   with enums/interfaces/static nested classes.

2. **File-mode SameAsJavac** — `.mvel` source files compiled both ways; load both sets of classes and
   compare method results, field values, and generic type information via reflection.

3. **Signature verification** — ASM `ClassReader` inspection of `Signature` attributes on classes,
   methods, and fields. Compare against javac-produced signatures for the same Java source.

4. **Maven plugin parity** — the existing 13 IT tests run with `backend=prefer` and `backend=require`.
   This is #736 Batch 5.

### 7.4 Coverage CI

The existing CI bytecode coverage job (expression mode) is extended: the Maven plugin's ITs run with
`prefer`, and the coverage stats are included in the job summary.

## 8. Scope boundaries

### In scope
- `BytecodeBackend` class with three-phase compilation
- `ClassHierarchy` extensions for file-mode class registration
- Generic `Signature` attributes in `IrBuilder` and `Signatures`
- Top-level enum, interface, and static nested class support in `IrBuilder`
- Maven plugin `<backend>` parameter
- Per-unit fallback with reporting
- Tests: BytecodeBackendTest, file-mode SameAsJavac, signature verification, Maven plugin parity

### Out of scope (follow-up issues)
- Closing remaining 84 expression-mode left-to-javac constructs
- Moving MVEL sugar lowering from the rewriter into IR passes
- Making `prefer` the default for expression mode or file mode
- IDE debugging integration (IntelliJ, VS Code)
- Language server (#737)
- File-mode `BytecodeBackend` for interpreted mode (not applicable — interpreted mode has its own path)

## References

- `docs/specs/issue-731-direct-bytecode-backend/2026-12-26-direct-bytecode-backend-design.md` — existing spec (sections 1-13)
- `mvel3-compiler/src/main/java/org/mvel3/compiler/backend/TranspileBackend.java` — the peer backend
- `mvel3-core/src/main/java/org/mvel3/bytecode/BytecodeCompiler.java` — expression-mode entry point
- `mvel3-core/src/main/java/org/mvel3/bytecode/IrBuilder.java` — IR builder (5837 lines)
- `mvel3-core/src/main/java/org/mvel3/bytecode/IrEmitter.java` — ASM emitter (1193 lines)
- `mvel3-core/src/main/java/org/mvel3/bytecode/ir/Ir.java` — the IR (715 lines)
- `mvel3-core/src/main/java/org/mvel3/bytecode/ClassHierarchy.java` — class hierarchy resolution
- `mvel3-core/src/main/java/org/mvel3/bytecode/Signatures.java` — existing signature support
- `mvel3-compiler/src/main/java/org/mvel3/compiler/TwoPassCompiler.java` — two-pass compilation
- `mvel3-compiler/src/main/java/org/mvel3/compiler/MvelProjectCompiler.java` — project compiler
- `mvel3-compiler/src/main/java/org/mvel3/compiler/MvelCompilationUnit.java` — compilation unit
- mvel/mvel#619 — file-mode design (backend seam)
- mvel/mvel#736 — Maven plugin (Batch 5 blocked by this)
