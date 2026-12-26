# MVEL File-Mode Compilation — Design Document

**Issue:** mvel/mvel#619
**Date:** 2026-12-26
**Status:** Draft

## Overview

MVEL3 currently operates as an expression language — pass a string, compile and
evaluate it. The transpiler pipeline (ANTLR4 → JavaParser AST → Java source →
bytecode) already produces full compilation units, and the ANTLR4 grammar
parses full Java syntax up to JDK 23. This design extends MVEL3 to compile
whole `.mvel` files as a project — source roots, cross-file type resolution,
schema discovery, and build tool integration.

**Language level note:** The ANTLR4 grammar accepts full Java syntax up to
JDK 23. The JavaParser symbol solver currently operates at `JAVA_15`
(hardcoded in `MVELTranspiler.transpile()`). Java 17+ constructs (sealed
classes, records, pattern matching) are grammar-accepted but may fail symbol
resolution until the language level is raised. Raising to at minimum `JAVA_21`
is a Stage 2 prerequisite.

The design principle: **MVEL is a language, not a transpiler.** The developer
experience must be MVEL-native — errors reference `.mvel` files, debuggers
show `.mvel` source, stack traces name `.mvel` classes. The generated Java
intermediate (for the transpile backend) is a compiler implementation detail,
never visible to users.

## Prerequisites

Before Stage 2 (transpile backend) implementation begins:
- **`JacksonSchemaAdapter`**: already exists in `mvel3-trait-jackson`. No
  dependency on #677 for the compilation path.
- **MVELToJavaRewriter TODOs**: lines 1496 and 1792 in
  `MVELToJavaRewriter.java` must be fixed as Stage 2 prerequisites — they
  affect instance method resolution (unscoped method calls fall back to static
  resolution only) and inline cast handling (reference types only, not
  primitives or arrays) in file-mode code paths.
- **JavaParser language level**: `MVELTranspiler` hardcodes `JAVA_15`. This
  must be raised (at minimum to `JAVA_21`) as part of Stage 2 to support
  the full Java subset the ANTLR4 grammar accepts.
- **`super` handling (qualified form)**: `TolerantMemberReferenceExpressionConverter`
  throws `UnsupportedOperationException` for `expression.super.suffix`
  (qualified super references, e.g. `Outer.super.method()`). This is distinct
  from typical `super.method()` calls, which go through `SuperExpr` and are
  fully handled. File-mode does not require qualified super references; this
  TODO is deferred.

## Architecture

The compiler splits into a **shared front-end** and **pluggable backends**.
Everything that makes MVEL a language belongs in the front-end. Backends are
interchangeable execution strategies.

```
┌─────────────────────────────────────────────────┐
│                 Project Model                    │
│  Source roots, schema roots, classpath, config   │
└───────────────────────┬─────────────────────────┘
                        │
┌───────────────────────▼─────────────────────────┐
│              Shared Front-End                    │
│                                                  │
│  Schema Discovery → TypeDescriptor registry      │
│  Source Discovery → compilation order            │
│  ANTLR4 Parser → JavaParser AST                 │
│  MvelTypeSolver (Java + schema + cross-file)    │
│  Semantic Analysis (type check, resolve)         │
│  SourcePositionMap (per-file position tracking)  │
│                                                  │
│  Errors from this layer are always .mvel-native  │
└──┬──────────────────┬───────────────────┬───────┘
   │                  │                   │
   ▼                  ▼                   ▼
Transpile-to-Java  Interpreter    Direct-to-Bytecode
  Rewrite → javac    AST walk        AST → ASM
  SMAP inject        ClassFilter     SMAP embed
  Error map back     (defense)       (future)
```

### Three Compilation Paths

Each path serves a distinct deployment need:

1. **Transpile-to-Java** (current, extended): Leverages javac type checking
   and JIT optimization. The workhorse for production deployment.

2. **Interpreter**: Executes MVEL directly without javac. First-class
   production mode — not a development convenience. Primary use case: LLM
   code execution, where generated MVEL code runs in a controlled environment
   with ClassFilter providing defense-in-depth.

3. **Direct-to-bytecode** (future): Eliminates the Java intermediate layer.
   Designed for in the architecture, not implemented in this issue.

### Full Backend Parity

All backends handle the full `.mvel` file syntax — classes, methods, fields,
imports, everything. The front-end does all semantic work (parsing, type
checking, schema resolution). Backends are purely emission/execution layers.

Code tested in compiled mode works identically when run interpreted in a
sandbox. This is not negotiable — partial parity creates a dialect split
that becomes impossible to close.

## Project Model

### Source Tree Structure

`.mvel` files and `.schema.json`/`.schema.yaml` files coexist in the same
source tree. Package names derive from directory structure, following Java
convention:

```
my-project/
├── pom.xml
├── src/
│   ├── main/
│   │   ├── java/                              # Regular Java source
│   │   └── mvel/                              # MVEL source + schemas
│   │       └── com/example/
│   │           ├── model/
│   │           │   ├── Employee.schema.json    # → com.example.model.Employee
│   │           │   └── Address.schema.yaml     # → com.example.model.Address
│   │           └── service/
│   │               └── PayrollService.mvel     # → com.example.service.PayrollService
│   └── test/
│       ├── java/
│       └── mvel/
└── target/
    └── classes/                               # Compiled bytecode
```

Types are types regardless of definition format. A type is defined in exactly
one place — either a `.mvel` file, a `.schema.json`/`.schema.yaml` file, or a
`.java` class on the classpath. Never multiple. The discovery phase detects
collisions across all sources and reports them as a compiler error naming both
conflicting source files, before any `MetaModel.register()` call.

### Schema Files

Schema files define data types without implementation. They are the MVEL
equivalent of TypeScript `.d.ts` declaration files — the compiler resolves
types from them during analysis, and the trait system handles data access
at runtime.

Supported formats:
- **JSON Schema** (`.schema.json`) — parsed via `JacksonSchemaAdapter`
- **YAML Schema** (`.schema.yaml`) — parsed via Jackson YAML support
- **Custom formats** — extensible via `SchemaAdapter<S>` SPI

Schema discovery is a 5-step process:

1. **Scan source roots** for `.schema.json` and `.schema.yaml` files.
   FQN is always derived from filesystem path (directory structure +
   filename without extension), regardless of the schema's `title` field.
   The `title` field is a display name, not the type name.

2. **Scan classpath JARs** for `META-INF/mvel-schemas/`. All files ending
   in `.schema.json` or `.schema.yaml` are discovered. For JAR-packaged
   schemas there is no directory-to-package mapping, so FQN comes from the
   schema's `title` field (required, must be fully qualified). Library
   authors should use FQN-style titles (e.g. `com.example.model.Employee`)
   to avoid collisions. Priority: project-local schemas override
   dependencies; POM dependency order breaks ties among JARs.

3. **Parse each schema** to `TypeDescriptor` via the appropriate
   `SchemaAdapter`. The `SchemaAdapter<S>` interface changes from
   `fromSource(S source)` to `fromSource(S source, String fqn)` — the
   caller passes the filesystem-derived FQN (for source-root schemas) or the
   `title`-derived FQN (for JAR schemas). The adapter uses the FQN as the
   `TypeDescriptor` name instead of deriving it from schema content. Three
   existing implementations must be updated:
   - `JacksonSchemaAdapter` (`mvel3-trait-jackson`): uses `fqn` as the type
     name instead of `schema.get("title").asText()`; resolves `$ref` paths
     to FQN using the caller-provided naming context rather than stripping
     to bare simple names.
   - `JsonPSchemaAdapter` (`mvel3-trait-jsonp`): same pattern as Jackson.
   - `InterfaceSchemaAdapter` (`mvel3-core`): already derives FQN from the
     `Class<?>` source; updated to accept the `fqn` parameter for interface
     consistency (callers pass `source.getName()`).

   `PropertyDescriptor.typeName()` must always be fully qualified. Schema
   adapters must resolve `$ref` to FQN before creating `PropertyDescriptor`.

4. **Topological sort** all discovered `TypeDescriptor` objects by supertype
   dependency before registration. Supertypes must be registered before
   subtypes (enforced by `MetaModel.register()`). Cycle detection produces
   a user-visible error naming both types and their source files. Type name
   collisions across all sources (schema files and `.mvel` files) are
   detected here, before registration, with a compiler error naming both
   conflicting source files.

5. **Register** each `TypeDescriptor` in `MetaModel` (in topological order).

### .mvel File Content

A `.mvel` file is valid Java with MVEL sugar — the Pizza language principle.
Every valid Java program is a valid MVEL program with identical semantics.
MVEL adds syntax for concepts Java lacks but never redefines Java syntax.

```mvel
package com.example.service;

import com.example.model.Employee;
import com.example.model.Address;

class PayrollService {

    Money calculateBonus(Employee emp) {
        return emp.salary * 10%;
    }

    String formatAddress(Address addr) {
        return addr.street + ", " + addr.city ?? "Unknown";
    }
}
```

The ANTLR4 grammar already parses full Java syntax up to JDK 23. The
`Mvel3ToJavaParserVisitor` already handles all Java 17-23 constructs plus
MVEL extensions. `CompilationUnitCompilerTest` demonstrates the existing
whole-file compilation path. (See §Prerequisites for the JAVA_15 symbol
solver constraint that must be addressed for Stage 2.)

### Configuration

Convention over configuration. Most projects need zero configuration beyond
adding the Maven plugin. Optional overrides via plugin configuration or a
standalone config file.

**Maven plugin defaults (zero config):**
- Source root: `src/main/mvel/`
- Test root: `src/test/mvel/`
- Schemas: discovered alongside `.mvel` files
- Mode: compiled (transpile-to-Java)
- Output: `target/classes/`

**Optional configuration (pom.xml):**
```xml
<configuration>
    <mode>compiled</mode>
    <sourceRoots>
        <sourceRoot>src/main/mvel</sourceRoot>
    </sourceRoots>
    <features>
        <units>true</units>
        <imperfect>true</imperfect>
    </features>
</configuration>
```

## MvelTypeSolver — Custom Type Resolution

The core of schema type integration. Extends JavaParser's `TypeSolver`
interface to resolve types from three sources:

```
MvelTypeSolver (CombinedTypeSolver)
├── MetaModelTypeSolver       # Resolves schema types from MetaModel
├── MvelSourceTypeSolver      # Resolves from other .mvel files
└── ReflectionTypeSolver      # Resolves from Java classpath (existing)
```

### MetaModelTypeSolver

Implements JavaParser's `TypeSolver` by wrapping `TypeDescriptor` data
in `ResolvedReferenceType` instances. When the symbol solver asks "what
is Employee?", the `MetaModelTypeSolver` checks the `MetaModel` and
returns a resolved type with known properties, supertypes, and cardinalities.

`MetaModel` already fulfils every role a separate schema registry would play:
it has `register(TypeDescriptor)`, `getType(String)`, `findProperty()`,
`isSubtype()`, `collectAllProperties()`, and concurrent hash maps throughout.
The existing `InterpretedEvaluator.withMetaModel(MetaModel)` already threads
`MetaModel` through to `EvalContext`. The same `MetaModel` instance serves
both compile-time type resolution and runtime data access — no parallel
registry to keep in sync.

```java
class MetaModelTypeSolver implements TypeSolver {
    private final MetaModel metaModel;

    @Override
    public SymbolReference<ResolvedReferenceTypeDeclaration> tryToSolveType(String name) {
        TypeDescriptor td = metaModel.getType(name);
        if (td == null) return SymbolReference.unsolved();
        return SymbolReference.solved(new SchemaTypeDeclaration(td));
    }
}
```

`SchemaTypeDeclaration` implements `ResolvedReferenceTypeDeclaration` backed
by `TypeDescriptor`. It exposes:
- Properties as fields (from `PropertyDescriptor`)
- Getter/setter methods synthesized from properties
- Supertypes from `TypeDescriptor.supertypes()`
- Cardinality info for collection-typed properties

### MvelSourceTypeSolver

Resolves types defined in other `.mvel` files in the same project. Populated
during the first pass of two-pass compilation (see below). Contains type
signatures (class name, method signatures, field types) extracted from parsed
`.mvel` files. All type names are stored as FQN — see §Pass 1.

### Schema Types Are Full Citizens

Schema types have no inherent limitations. All operations work:

**Canonical companion type:** All schema type companions are Java interfaces
— one consistent representation per schema type, regardless of how it is used
in MVEL. Companions are never abstract classes. This ensures a single companion
artifact per schema type that all `.mvel` files can reference consistently.

| Operation | How it works |
|-----------|-------------|
| Field of schema type | Front-end validates; backend generates appropriate access |
| Method param/return | Same — schema type in signatures, backend handles representation |
| `extends SchemaType` | Transpile: maps to `implements` companion interface (trait composition — all properties included). Interpreter: native |
| `implements SchemaType` | Transpile: maps to `implements` companion interface. Interpreter: native |
| `instanceof SchemaType` | Transpile: companion interface enables JVM instanceof. Interpreter: TypeDescriptor check |
| `new SchemaType()` | Static factory method `SchemaType.create(...)` — required properties are factory parameters; non-required default to null. Creates Map backing store + trait proxy implementing the companion interface. |
| Property access | Rewritten to trait proxy calls (transpile) or MetaModel resolution (interpreter) |

In MVEL, `extends` on a schema type means trait composition (all properties
included), not Java class inheritance. Schema types are interface-like by
nature — they define a property contract with no implementation to extend.

**Transpile backend companion types:** When the transpiler encounters schema
types in a compilation unit, it generates internal companion Java interfaces
in-memory. These are compiled alongside the `.mvel`-generated Java in the same
`KieMemoryCompiler` call. They are compiler artifacts — never written to disk,
never visible to users.

**Companion link-back:** Schema-only types are initially registered in
`MetaModel` with `javaType = null` (the `SchemaAdapter` does not know the
companion `Class<?>` at discovery time). After companion interfaces are
compiled and loaded, the companion `Class<?>` must be linked to the
`TypeDescriptor`. Since `TypeDescriptor` is an immutable record and
`MetaModel.register()` rejects duplicates, `MetaModel` provides a
`linkJavaType(String name, Class<?> javaType)` method that atomically
replaces the `TypeDescriptor` for a given name with a new one carrying the
companion `Class<?>`, and updates both the `typesByName` and `typesByClass`
maps. This link-back must happen before any `TraitProxy.create()` call for
the type — without it, `TraitProxy` falls through to `TraitView` (which does
not implement the companion interface) and `instanceof` fails.

**Ordering:** Schema discovery → `MetaModel.register()` with `javaType=null`
→ companion interface generation → compilation → class loading →
`MetaModel.linkJavaType()` → runtime proxying works.

**Interpreter:** Resolves schema types directly from the `MetaModel` via
`TypeDescriptor`. Property access through `MetaModel` + `DataAccessor`. Type
hierarchy via `TypeDescriptor.supertypes()`. No companion types needed.

**Reflection behaviour:** In the transpile backend, `getClass()` on a
schema-typed object returns the companion type's class (an internal name).
Use `metaModel.getTypeForClass(obj.getClass())` → `TypeDescriptor.name()` to
get the logical MVEL type name (e.g. `com.example.model.Employee`). The
companion class name is an implementation detail — user code should use
`instanceof` for type checks, not `getClass().getName()`. In the interpreter,
`getClass()` returns the proxy class; the same `MetaModel` lookup provides
the logical name.

**#682 interaction:** File-mode `.mvel` classes using schema types do not
automatically opt into core+dynamic storage (#682). Coordination between
file-mode companion generation (#619) and core+dynamic MVEL syntax (#682)
is deferred to after both issues are closed.

## Two-Pass Compilation

Cross-file type resolution requires knowing what types exist in all `.mvel`
files before analyzing any of them. Two-pass compilation handles this,
including circular references:

### Pass 1: Signature Extraction

Parse all `.mvel` files via ANTLR4 → JavaParser AST. Extract type signatures
without resolving method bodies:

- Class/interface name and package
- Superclass and implemented interfaces
- Field names and types
- Method signatures (name, parameters, return type)
- Import statements

All type names extracted during Pass 1 must be FQN-qualified using each
file's package declaration and import statements before registration in
`MvelSourceTypeSolver`. Without FQN qualification, `Employee` from file A
(importing `com.example.model.Employee`) and `Employee` from file B
(importing `com.example.payroll.Employee`) would collide. The import list
is retained per file to enable this qualification.

Register extracted signatures in `MvelSourceTypeSolver`. This is lightweight
— no symbol resolution, no rewriting, no type checking of method bodies.

### Pass 2: Full Semantic Analysis

With all type signatures available (from `.mvel` files, schemas, and Java
classpath), perform full semantic analysis on each file:

- Symbol resolution via `MvelTypeSolver`
- Type checking of method bodies
- Schema type property resolution
- Error collection with `.mvel` source positions
- Build `SourcePositionMap` per file

After Pass 2, each file has a fully resolved `MvelCompilationUnit` ready for
backend emission/execution.

### Error Recovery

The two-pass compiler collects errors rather than aborting on first failure:

1. **Parse error in Pass 1:** The file is excluded from
   `MvelSourceTypeSolver`. Dependent files will get "unresolved type" errors
   — these cascading errors are annotated with the root cause
   ("caused by parse error in PayrollService.mvel:12") so the developer sees
   the actionable error, not just the cascade.

2. **Schema parse failure:** A malformed schema file produces a diagnostic
   but does not abort compilation. Dependent `.mvel` files get annotated
   "unresolved type" errors as above.

3. **Pass 2 errors:** Each file compiles independently in Pass 2. A semantic
   error in file A does not prevent file B from compiling. All errors are
   collected in `ProjectCompilationResult.diagnostics()` and reported
   together.

### Compilation Order

Pass 1 has no dependency ordering requirement — it only extracts signatures.
Pass 2 can process files in any order because all signatures are already
registered. No topological sort needed. Circular references work naturally.

## Source Position Mapping

The bridge between generated Java and `.mvel` source. Three consumers:
error mapping, debugger integration, and stack trace sanitization.

**Name collision note:** The existing `org.mvel3.transpiler.SourcePositionMap`
is a utility class with a single static method `cleanJavacErrors(String)`.
The new `SourcePositionMap` record defined here (in `mvel3-compiler`) replaces
it. The existing `cleanJavacErrors()` regex approach is obsoleted by real
position mapping, and `MVELCompiler`'s exception handler is updated to use the
new mapping.

### Building the Map

During transpilation, AST nodes carry their `.mvel` source positions from
ANTLR4 parsing. When rewriters create new nodes (replacing MVEL constructs
with Java equivalents), the new nodes inherit the source position of the
MVEL node they replace.

A **position-tracking printer** extends JavaParser's pretty printer to record
which `.mvel` source line produced each generated Java output line:

```java
record SourcePositionMap(
    String mvelFile,              // source file path
    int[] javaLineToMvelLine,     // generated Java line N → .mvel line M
    Supplier<String> mvelSource   // lazy — only evaluated when file inaccessible
)
```

Line-level mapping covers the vast majority of cases. Fine-grained column
mapping can be added incrementally. The `mvelSource` supplier avoids retaining
full source text of every compiled file in heap for the program's lifetime.

### Error Mapping (Transpile Backend)

When javac emits a diagnostic at generated Java line N:

1. Look up `sourceMap.javaLineToMvelLine[N]` → `.mvel` line M
2. Report error referencing the `.mvel` file and line M
3. Never expose generated Java file names or line numbers

Replaces the current `SourcePositionMap.cleanJavacErrors()` regex approach
with real position mapping.

### JSR-45 SMAP — Debugger Integration

The JVM's `SourceDebugExtension` class attribute (JSR-45) lets debuggers
display non-Java source files. This is the standard mechanism used by JSPs,
Groovy, and Kotlin for source-level debugging.

**Injection point:** After `KieMemoryCompiler.compile()` returns bytecode,
before class loading, use ASM to inject the SMAP attribute:

```
SMAP
PayrollService.java
MVEL
*S MVEL
*F
+ 1 PayrollService.mvel
com/example/service/PayrollService.mvel
*L
1#1,3:1
4#1:5
...
*E
```

Debuggers then show `PayrollService.mvel` source when stepping through code,
setting breakpoints, and inspecting variables. The generated Java is invisible.

**Source path convention:** The SMAP file path
(`com/example/service/PayrollService.mvel`) is relative to the MVEL source
root (`src/main/mvel/`). The Maven plugin registers `src/main/mvel/` as an
additional source root (via Build-Helper Maven Plugin conventions) so IDEs
can resolve `.mvel` files from the SMAP paths.

**Source availability:** Debuggers need access to the actual `.mvel` source
files. The Maven plugin copies `.mvel` sources into the JAR under
`META-INF/mvel-sources/` following the same path convention (like Kotlin
includes `.kt` files). IDEs can also read `.mvel` files directly from the
source tree during development. The `SourcePositionMap.mvelSource` supplier
carries the source text for cases where the original file is not accessible.

### Stack Trace Sanitization

`Throwable.getStackTrace()` returns Java-level frames with generated class
names. `MvelStackTraceUtils.sanitize(throwable)`:

- Rewrites frame file names and line numbers using `SourcePositionMap`
- Strips internal MVEL frames (rewriter infrastructure, trait proxy internals)
- Result: `at com.example.service.PayrollService.calculateBonus(PayrollService.mvel:12)`
  not `at org.mvel3.GeneratorEvaluator__abc.eval(GeneratorEvaluator__abc.java:47)`

**Registry:** `ClassManager` maintains a `Map<String, SourcePositionMap>`
keyed by generated class FQN, populated during the SMAP injection step (after
compilation, before class loading). `MvelStackTraceUtils.sanitize()` looks up
each `StackTraceElement.getClassName()` in this registry.

**Call site:** `MvelStackTraceUtils.sanitize(throwable)` is a user-called
utility, not an automatic intercept — MVEL-compiled code runs alongside Java,
and not all callers want sanitization. The recommended pattern for LLM
execution and REPL contexts:

```java
try {
    result = compiledUnit.invoke(...);
} catch (Exception e) {
    MvelStackTraceUtils.sanitize(e);
    throw e;
}
```

### Interpreter — No Mapping Needed

The interpreter walks the AST directly with `.mvel` source positions.
Errors and debugging are natively `.mvel`-referenced.

**Interpreter stack traces:** The interpreter maintains a call stack mirroring
the AST walk. When building `StackTraceElement` objects, it uses the MVEL
class name (e.g. `com.example.service.PayrollService`), the MVEL method name,
the `.mvel` file name, and the AST node's source line number. These are real
`StackTraceElement` instances that appear naturally in exception output.

## Backend: Transpile-to-Java

Extends the existing transpilation pipeline to handle whole-file compilation.

### Pipeline Extension

The current pipeline handles single expressions:
```
expression → parse → rewrite → wrap in evaluator class → javac → bytecode
```

File-mode extends this to handle full compilation units:
```
.mvel file → parse → (already a compilation unit) → rewrite method bodies
           → generate companion interfaces for schema references
           → javac (all files + companions together) → SMAP inject → bytecode
```

The key difference: file-mode `.mvel` files ARE compilation units. The
`CompilationUnitGenerator` wrapping step (which creates an evaluator class
around an expression) is not needed. The `MVELToJavaRewriter` runs on each
method body within the user-defined class, same as today.

### Schema Type Companion Generation

When a `.mvel` file references schema types, the transpile backend generates
internal companion Java interfaces:

1. `MvelCompilationUnit.referencedSchemaTypes` lists schema types used
2. For each, generate an in-memory Java interface with methods synthesized
   from `TypeDescriptor` properties (getters, setters, using FQN types)
3. Compile companions alongside `.mvel`-generated Java in the same
   `KieMemoryCompiler` call
4. After class loading, call `MetaModel.linkJavaType()` to associate each
   companion `Class<?>` with its `TypeDescriptor`
5. At runtime, trait proxying provides the implementation

Companions are:
- Always Java interfaces (never abstract classes)
- Generated in-memory, never written to disk
- Named with internal conventions (not user-facing)
- Compiled in the same javac invocation as the `.mvel`-generated code

### Batch Compilation

All `.mvel` files in a project (plus their companion types) are compiled in a
single `KieMemoryCompiler.compile()` call. This gives javac visibility across
all files for cross-reference resolution and enables whole-program optimisation
where javac supports it.

**File-mode bypasses lambda persistence entirely.** `LambdaRuntime` /
`LambdaCatalog` / lambda-keyed deduplication only apply to expression-mode
(single evaluator classes). File-mode produces named classes with no lambda
key concept.

**Class loading — two modes:**

1. **Maven plugin** (`KieMemoryCompiler.compileAndPersist()`): writes `.class`
   files to `target/classes/`. Loaded from classpath at runtime. No issue with
   cross-class references — standard classloader resolution.

2. **In-JVM dynamic** (REPL, LLM execution): `ClassManager` gains
   `defineNamedClasses(Map<String, byte[]>)` that creates one
   `ByteArrayClassLoader` per compilation unit, loading all classes together
   so cross-class FQN references resolve within the shared loader. The
   existing `defineHiddenClass()` path is unchanged for single expression
   evaluators (self-contained, no cross-class references). Hidden classes
   are anonymous — not in the named loader namespace — so they cannot be
   used for multi-class file-mode output where classes reference each other
   by FQN.

## Backend: Interpreter

`MvelFileInterpreter` — a new class for file-mode interpretation. Not a
subclass or extension of `InterpretedEvaluator`.

### Why a New Class

The existing `InterpretedEvaluator` calls
`Antlr4MvelParser.parseExpressionAsAntlrAST()` — it handles expressions only,
via `Mvel3InterpreterVisitor`. It has zero infrastructure for class
declarations, method dispatch, field storage, or inheritance.

`MvelFileInterpreter` parses full compilation units, manages a class
definition registry, dispatches methods with correct method resolution
order, and reuses `Mvel3InterpreterVisitor` for leaf-level expression
evaluation within method bodies. The expression evaluation engine, eval
context, `MetaModel` integration, and `Mvel3InterpreterVisitor` are all
reused at the leaf level. What is new is class declaration management,
method dispatch, field storage, and schema type integration.

### File-Mode Scope

- **Class declarations** — register class structure, fields, constructors
- **Method dispatch** — resolve and invoke methods on interpreter-managed objects
- **Field access** — read/write fields with type checking
- **Inheritance** — super calls, method resolution order
- **Schema type operations** — property access via `MetaModel` + `DataAccessor`
- **Import resolution** — resolve type names from imports

### LLM Code Execution

MVEL `ClassFilter` provides **defense-in-depth for trusted-but-imperfect
code** (e.g. LLM output), not a full security sandbox against adversarial
code. This directly reflects `ClassFilter`'s documented contract:
"Defense-in-depth, not a security boundary. Expression authors are trusted.
This filter operates on the generated Java source and cannot stop
reflection-based lookups (e.g. `Class.forName`)."

For the **transpile backend**, `ClassFilterValidator.validate()` operates on
the generated Java `CompilationUnit` (static analysis of class references
before javac compilation).

For the **interpreter**, there is no generated Java — the interpreter walks
the ANTLR AST directly. Static `ClassFilterValidator` does not apply.
`MvelFileInterpreter` enforces ClassFilter dynamically at three points:

- **Method calls:** check the receiver's declaring class against the
  ClassFilter before dispatch
- **Object instantiation:** check the constructed type before creating
  the instance
- **Import resolution:** check each imported class against the ClassFilter
  when resolving imports

This provides the same categorical coverage as static analysis, applied at
interpretation time. The reflection bypass limitation is fundamental and
unchanged — `ClassFilter` does not intercept `Class.forName()` or other
reflective access.

### No Source Mapping Required

The interpreter operates on the AST with `.mvel` source positions throughout.
Errors reference `.mvel` files natively. Stack traces are built from the AST
walk stack. Debugging is direct — the interpreter IS the runtime.

## Backend: Direct-to-Bytecode (Future)

The `ProjectCompilationResult` → backend interface accommodates a
direct-to-bytecode backend without changes to the front-end. The existing
`ClassManager.java` TODO at line 78 ("in the future this should use JavaParser
AST, to avoid the compilation steps") is the seed of this work. Detailed
design is deferred to a separate spec/ADR.

## Build Integration — Maven Plugin

### Plugin Design

```xml
<plugin>
    <groupId>org.mvel</groupId>
    <artifactId>mvel3-maven-plugin</artifactId>
    <version>${mvel3.version}</version>
    <executions>
        <execution>
            <goals><goal>compile</goal></goals>
        </execution>
        <execution>
            <goals><goal>test-compile</goal></goals>
        </execution>
    </executions>
</plugin>
```

### Execution Phases

- `compile` goal → `compile` phase: compiles `.mvel` and schema files
  directly to bytecode in `target/classes/`. Like Kotlin/Groovy plugins,
  this produces `.class` files directly — not generated `.java` source.
- `test-compile` goal → `test-compile` phase: same for test code.

Both goals bind to their respective `compile` phases (not `generate-sources`)
because the plugin produces bytecode, not Java source. The generated Java
intermediate is in-memory only, never written to disk.

**Plugin execution order:** When both `mvel3-maven-plugin` and
`maven-compiler-plugin` bind to the `compile` phase, POM declaration order
determines execution. If the MVEL plugin runs first, its `.class` output
lands in `target/classes/` before javac runs — making `.java` → `.mvel`
references work incidentally. This is not a guaranteed joint compilation
feature; it depends on plugin execution order and may break with complex
multi-module builds. Formal bidirectional support (Groovy-style stub
generation) is an architectural capability for later.

**Incremental compilation:** The initial implementation compiles all `.mvel`
files in a single batch. Incremental compilation (file change tracking,
dependency tracking, selective recompilation) is deferred to a separate issue.
Note that two-pass compilation constrains incrementality: Pass 1 must still
scan all files to maintain `MvelSourceTypeSolver` signatures even when only
a subset changed. The incremental design must account for this.

### Cross-Language References

`.mvel` → `.java`: works because Java classes are on the classpath.

`.java` → `.mvel`: **not supported; treat as unreliable.** This works
incidentally in single-module builds when the MVEL plugin runs before
`maven-compiler-plugin` (POM declaration order), but multi-module Maven builds
cannot guarantee cross-module plugin execution order. Users should not depend
on `.java` → `.mvel` references. Full bidirectional support (Groovy-style
stub generation) is an architectural capability, not an initial requirement.

## MvelProjectCompiler — Public API

The top-level API for project compilation, satisfying #625 (Tier 2 item 15:
"Compilation unit builder for file mode"):

```java
public final class MvelProjectCompiler {
    public static Builder builder() { ... }
    public ProjectCompilationResult compile() { ... }

    public static final class Builder {
        public Builder sourceRoot(Path dir)           // multiple roots supported
        public Builder schemaRoot(Path dir)            // defaults to sourceRoot
        public Builder classLoader(ClassLoader cl)
        public Builder metaModel(MetaModel mm)         // shared MetaModel instance
        public Builder mode(CompilationMode mode)      // COMPILED (default) or INTERPRETED
        public Builder classFilter(ClassFilter filter)
        public Builder outputDir(Path dir)             // for Maven plugin (COMPILED mode)
        public Builder features(MvelFeatures feats)
        public MvelProjectCompiler build()
    }
}
```

Errors are surfaced via `ProjectCompilationResult.diagnostics()`, not thrown
during compilation. Callers collect all errors before deciding whether to
abort. Only entirely unparseable input (e.g. I/O failure reading a source
root) throws.

## Tooling Enablement (Future)

The shared front-end architecture naturally enables language tooling as
future work, not in scope for #619:

### LSP Server

An `MvelLanguageServer` wraps the shared front-end:
- **Completion**: `MvelTypeSolver` provides type info for all three type
  sources (Java, schema, `.mvel`-defined)
- **Diagnostics**: Front-end semantic analysis reports errors in real-time
- **Go-to-definition**: Cross-file and cross-language navigation
- **Hover info**: Type information including schema-derived types

### IDE Plugins

IntelliJ and VS Code plugins consuming the LSP or wrapping the front-end
directly. `.mvel` files get syntax highlighting (from ANTLR4 grammar),
error markers, navigation, and refactoring support.

### REPL

Interpreted backend + interactive loop. Full file syntax in a shell session.
Schema types available if schemas are on the REPL classpath. Useful for
exploration, prototyping, and LLM-generated code testing.

## Backend Abstraction

The front-end produces a `ProjectCompilationResult` consumed by any backend:

```java
record ProjectCompilationResult(
    List<MvelCompilationUnit> units,
    MetaModel metaModel,
    MvelTypeSolver typeSolver,
    List<MvelDiagnostic> diagnostics
)

record MvelCompilationUnit(
    String mvelFile,
    String packageName,
    CompilationUnit ast,
    SourcePositionMap sourceMap,
    Set<String> referencedSchemaTypes
)

record MvelDiagnostic(
    Severity severity,
    Phase phase,
    String file,
    int line,
    int column,
    String errorCode,
    String message
) {
    enum Severity { ERROR, WARNING, INFO }
    enum Phase { PARSE, SCHEMA_DISCOVERY, SIGNATURE_EXTRACTION,
                 SEMANTIC_ANALYSIS, CODEGEN }
}
```

Backends receive the same input:
- **Transpile**: rewrite ASTs → generate companions → javac → SMAP → bytecode
- **Interpreter**: walk ASTs → resolve schema types → execute with ClassFilter
- **Direct-to-bytecode** (future): emit bytecode → embed SMAP

## Module Structure

```
mvel3-parent/
├── mvel3-core/                    # Existing — expression compilation
├── mvel3-compiler/                # NEW — project compiler, front-end, backends
│   ├── MvelProjectCompiler        # Top-level project compilation API
│   ├── MetaModelTypeSolver        # Schema type resolution via MetaModel
│   ├── MvelTypeSolver             # Custom CombinedTypeSolver
│   ├── MvelSourceTypeSolver       # Cross-file .mvel type resolution
│   ├── MvelFileInterpreter        # File-mode interpreter
│   ├── SourcePositionMap          # Position mapping (replaces existing utility)
│   ├── SmapGenerator              # JSR-45 SMAP generation
│   └── MvelStackTraceUtils        # Stack trace sanitization
├── mvel3-maven-plugin/            # NEW — Maven plugin
├── mvel3-trait-jackson/           # Existing — Jackson DataAccessor
├── mvel3-trait-jsonp/             # Existing — JSON-P DataAccessor
└── mvel3-trait-bytebuddy/         # Existing — runtime interface generation
```

The `mvel3-compiler` module depends on `mvel3-core` and extends it with
project-level compilation. The `mvel3-maven-plugin` depends on
`mvel3-compiler` and provides the Maven integration.

## Testing Strategy

This is a compiler. Compilers must be rock solid — users build entire
projects on the assumption that if the compiler accepts code, it works.
Testing strategy has four layers: themed test projects, the file-mode
TCK, error scenario coverage, and DX verification.

### Themed Test Projects

Test fixtures are realistic projects, not abstract toy examples. Each
project is a self-contained directory under `mvel3-compiler/src/test/
resources/projects/` with `.mvel` files, schema files, and expected
outputs. Projects use themed, real-world scenarios that demonstrate what
MVEL3 file-mode enables.

| Project | What it tests |
|---------|--------------|
| `hospital/` | Medical records — `Patient.schema.json`, `Doctor.schema.json`, `Appointment.mvel` service. Schema types as method params/returns, property access, `new SchemaType()` with required fields. |
| `inventory/` | Warehouse management — `Product.schema.yaml`, `Warehouse.mvel`, `StockReport.mvel`. Cross-file references between `.mvel` classes. MVEL sugar (null-safe, collection literals, percentages). |
| `circular/` | Two `.mvel` classes referencing each other. Proves two-pass compilation handles circular dependencies. |
| `schema-hierarchy/` | Schema types with supertypes — `Entity.schema.json` → `Person.schema.json` → `Employee.schema.json`. Tests topological sort, `extends SchemaType`, `instanceof` across the hierarchy. |
| `mixed-sources/` | `.mvel` classes using Java types from classpath AND schema types. Tests the three-source type resolver working together. |
| `error-cases/` | Intentionally broken projects — malformed schemas, unresolved types, duplicate type names, circular schema supertypes. Each subdirectory tests one error scenario. |

Each project has an `expected/` directory or inline assertions defining
the expected compilation result — either successfully compiled classes
with verifiable behaviour, or specific diagnostics.

### File-Mode TCK

The file-mode TCK (`MvelFileCompilerTCK`) is a compatibility test kit
that runs every test project through both compilation paths:

```java
@ParameterizedTest
@MethodSource("testProjects")
void compiledModeProducesCorrectResults(Path projectRoot) {
    ProjectCompilationResult result = MvelProjectCompiler.builder()
        .sourceRoot(projectRoot)
        .mode(CompilationMode.COMPILED)
        .build().compile();

    assertThat(result.hasErrors()).isFalse();
    // Load, instantiate, invoke, verify results
}

@ParameterizedTest
@MethodSource("testProjects")
void interpretedModeMatchesCompiledMode(Path projectRoot) {
    // Compile in both modes, verify identical results
}
```

**Backend parity is tested, not assumed.** For every test project, both
backends must produce identical observable behaviour. This is a hard
gate — a test that passes compiled but fails interpreted (or vice versa)
is a parity violation. Parity tests compare: return values, side effects,
exception types and messages, property access results.

**TCK test structure follows the project's existing convention:**
themed scenarios with real-world domain names, assert on state not
survival, every assertion verifies a specific observable outcome.

### End-to-End Scenarios

Each scenario exercises the full pipeline: discovery → type resolution →
two-pass compilation → companion generation → javac → class loading →
execution → result verification.

| Scenario | What it proves |
|----------|---------------|
| **Schema property access** | `.mvel` class receives schema-typed parameter, accesses properties, returns computed value. Result is correct. |
| **Cross-file method call** | `A.mvel` instantiates `B.mvel`, calls a method on it, receives the return value. Both classes compile and load together. |
| **Schema type hierarchy** | `Employee extends Person` where both are schemas. `instanceof Person` returns true for an Employee. Property access walks the hierarchy. |
| **New schema type** | `new Employee(name)` creates a Map-backed instance. Set properties. Read them back. `instanceof Employee` returns true. |
| **MVEL sugar in file mode** | Null-safe operators, collection literals, percentages, unit types — all work in method bodies of `.mvel` classes, not just standalone expressions. |
| **Compile error position** | A type error in `PayrollService.mvel` line 12 produces a diagnostic referencing `PayrollService.mvel:12`, not a generated Java file. |
| **SMAP in bytecode** | Compiled bytecode contains a SourceDebugExtension attribute with valid SMAP referencing the `.mvel` source file. |
| **Stack trace sanitization** | An exception thrown from compiled `.mvel` code, after sanitization, shows `.mvel` file names and mapped line numbers. |
| **Schema type as return type** | A `.mvel` method returns a schema type. Caller accesses properties on the returned value. Type safety enforced at compile time. |
| **Mixed Java + schema types** | A `.mvel` class uses both Java classpath types (`List`, `Map`, custom POJOs) and schema types in the same method. Type resolver handles all three sources. |

### Error Scenario Coverage

Error tests verify that the compiler produces **useful, actionable
diagnostics** — not just that it rejects bad code.

| Error scenario | Expected diagnostic |
|----------------|-------------------|
| Unresolved schema type | `PayrollService.mvel:3 — cannot resolve type 'Employee'. No schema file or .mvel class defines this type.` |
| Duplicate type name (schema + .mvel) | `Collision: 'com.example.Employee' defined in both Employee.schema.json and Employee.mvel` |
| Circular schema supertypes | `Circular supertype dependency: A → B → A (in A.schema.json and B.schema.json)` |
| Schema property type mismatch | `PayrollService.mvel:7 — incompatible types: found java.lang.String, required java.lang.Integer for property 'age'` |
| Parse error in one file, others compile | `PayrollService.mvel:5 — parse error [...]. Note: StockReport.mvel compiled successfully.` |
| Cascading error annotation | `StockReport.mvel:2 — cannot resolve type 'PayrollService' (caused by parse error in PayrollService.mvel:5)` |
| Extends non-existent schema type | `Employee.mvel:1 — cannot extend 'Entity': type not found` |

Each error test asserts on:
1. The diagnostic message (human-readable, actionable)
2. The file name (always `.mvel` or `.schema.json`, never generated Java)
3. The line number (accurate to the `.mvel` source, not the generated output)
4. The severity (ERROR vs WARNING)
5. The phase (PARSE, SCHEMA_DISCOVERY, SEMANTIC_ANALYSIS, CODEGEN)

### DX Verification Tests

These tests verify the developer experience layer — the difference
between "it compiles" and "it feels like a real language."

**SMAP verification:**
```java
@Test
void smapAttributePresentInCompiledBytecode() {
    // Compile a project, get bytecode
    // Use ASM ClassReader to find SourceDebugExtension attribute
    // Parse SMAP: verify it references the .mvel file
    // Verify line mappings are plausible (monotonically increasing)
}
```

**Error position accuracy:**
```java
@Test
void errorPositionMatchesMvelSource() {
    // Compile a project with a known error at a specific line
    // Verify diagnostic.file() is the .mvel file
    // Verify diagnostic.line() matches the error line in .mvel source
    // Verify diagnostic.line() does NOT match any generated Java line
}
```

**Stack trace sanitization:**
```java
@Test
void sanitizedStackTraceReferencesMvelFiles() {
    // Compile and load a project
    // Execute code that throws an exception
    // Sanitize the stack trace
    // Verify: frame.getFileName() ends with ".mvel"
    // Verify: frame.getLineNumber() maps to the .mvel source line
    // Verify: no internal MVEL frames (GeneratorEvaluator, TraitProxy)
}
```

**No generated Java leaks:**
```java
@Test
void noGeneratedJavaInDiagnostics() {
    // Compile a project with multiple errors
    // For every diagnostic: assert file does not contain "GeneratorEvaluator"
    // For every diagnostic: assert file does not end with ".java"
    // For every diagnostic: assert message does not reference generated class names
}
```

### Test Quality Standard

All file-mode tests follow the project's existing convention from
CLAUDE.md:

- **Assert on state, not survival.** A test that compiles a project and
  doesn't assert the result is not a test.
- **Themed, real-world examples.** Hospital records, inventory
  management, payroll — not `Foo`, `Bar`, `Baz`.
- **TCK by default.** Every test belongs in the file-mode TCK unless
  specifically justified as a unit test.
- **Both modes tested.** A test that only runs compiled is half a test.
  Backend parity is not optional.

## Implementation Staging

This design is large. Implementation should be staged:

### Stage 1: Front-End Foundation
- `MvelProjectCompiler` — scan source roots, discover files
- Schema discovery (5-step process including topological sort) using `MetaModel`
- `MetaModelTypeSolver` — resolve schema types in JavaParser symbol solver
- Two-pass compilation — signature extraction (FQN-qualified) + full analysis
- `MvelSourceTypeSolver` — cross-file `.mvel` type resolution
- `SourcePositionMap` — position-tracking printer
- `MvelDiagnostic` — error collection and reporting
- Error recovery — parse errors in one file don't prevent other files

### Stage 2: Transpile Backend Extension
- **Prerequisite:** fix MVELToJavaRewriter TODOs (lines 1496, 1792)
- **Prerequisite:** raise JavaParser language level from JAVA_15 to JAVA_21+
- File-mode `MVELToJavaRewriter` — rewrite method bodies in user classes
- Schema type companion interface generation
- `MetaModel.linkJavaType()` — companion Class link-back after compilation
- `ClassManager.defineNamedClasses()` — ByteArrayClassLoader for in-JVM loading
- Batch compilation via `KieMemoryCompiler`
- SMAP injection via ASM
- Error mapping (javac diagnostics → `.mvel` positions)
- `MvelStackTraceUtils` with `ClassManager`-scoped SourcePositionMap registry

### Stage 3: Interpreter — `MvelFileInterpreter`
- Class declaration handling
- Method dispatch and field access
- Schema type operations via MetaModel
- Dynamic ClassFilter enforcement (method calls, instantiation, imports)
- Full backend parity verification against transpile backend

### Stage 4: Build Integration
- `mvel3-maven-plugin` — compile and test-compile goals
- Convention defaults
- Integration tests

### Stage 5: Tooling (Future)
- LSP server
- IDE plugins
- REPL
- Direct-to-bytecode backend

## References

- `mvel3-core/src/main/java/org/mvel3/MVEL.java` — current public API entry point
- `mvel3-core/src/main/java/org/mvel3/MVELCompiler.java` — current compilation engine
- `mvel3-core/src/main/java/org/mvel3/MVELBatchCompiler.java` — batch compilation
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELTranspiler.java` — transpilation engine
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` — AST rewriter
- `mvel3-core/src/main/java/org/mvel3/transpiler/SourcePositionMap.java` — current error cleaning (replaced by new SourcePositionMap record)
- `mvel3-core/src/main/java/org/mvel3/transpiler/VariableAnalyser.java` — variable discovery
- `mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java` — transpiler state
- `mvel3-core/src/main/java/org/mvel3/javacompiler/KieMemoryCompiler.java` — in-memory javac
- `mvel3-core/src/main/java/org/mvel3/ClassManager.java` — bytecode loading
- `mvel3-core/src/main/java/org/mvel3/trait/SchemaAdapter.java` — schema SPI
- `mvel3-core/src/main/java/org/mvel3/trait/TypeDescriptor.java` — schema type descriptor
- `mvel3-core/src/main/java/org/mvel3/trait/MetaModel.java` — runtime type registry
- `mvel3-core/src/main/java/org/mvel3/trait/TraitProxy.java` — dynamic proxy system
- `mvel3-core/src/main/java/org/mvel3/ClassFilter.java` — class access security
- `mvel3-core/src/test/java/org/mvel3/javacompiler/CompilationUnitCompilerTest.java` — existing whole-file test
- `mvel3-trait-jackson/src/main/java/org/mvel3/trait/jackson/JacksonSchemaAdapter.java` — JSON schema adapter
- `mvel3-trait-jsonp/src/main/java/org/mvel3/trait/jsonp/JsonPSchemaAdapter.java` — JSON-P schema adapter
- `docs/specs/issue-625-audit-public-apis/2026-12-12-public-api-audit-design.md` — API audit (Tier 2 item 15: compilation unit builder)
- `docs/specs/issue-677-pluggable-data-accessors/2026-12-22-pluggable-data-accessors-design.md` — data accessor SPI
- `docs/specs/issue-682-core-object-dynamic/2026-12-17-core-object-dynamic-store-design.md` — core+dynamic store proxying
- mvel/mvel#619 — this issue
- mvel/mvel#625 — public API audit (prerequisite design notes)
