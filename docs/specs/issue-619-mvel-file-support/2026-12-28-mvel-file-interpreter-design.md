# MvelFileInterpreter — File-Mode Interpretation with ClassFilter Enforcement

**Issue:** mvel/mvel#735
**Parent:** mvel/mvel#619 (Stage 3)
**Date:** 2026-12-28
**Status:** Draft

## Overview

Stage 3 of the file-mode compilation design. `MvelFileInterpreter` interprets
full `.mvel` files — class declarations, method dispatch, field access,
inheritance — without compiling to bytecode. Required for the LLM sandboxing
use case where dynamic ClassFilter enforcement must prevent access to
restricted APIs at runtime.

The interpreter reuses the existing `InterpretedClass` infrastructure (which
generates real JVM class shells via ASM with interpreted method bodies) and
extends it with FQN package support, a project-level class registry, and
verified ClassFilter enforcement.

## Architecture

```
MvelProjectCompiler.compile(INTERPRETED)
  → Shared Front-End (schema discovery, two-pass compilation, type resolution)
  → ProjectCompilationResult (MvelCompilationUnits with ANTLR4 + JavaParser ASTs)
  → MvelFileInterpreter
      → walks ANTLR4 CompilationUnitContext per file
      → creates InterpretedClass per top-level type declaration (FQN packages)
      → registers all classes in project-level EvalContext
      → returns ClassLoader with all interpreted classes
```

The front-end catches type errors before execution. The interpreter walks
the ANTLR4 AST for execution — `InterpretedClass` and
`Mvel3InterpreterVisitor` are ANTLR4-native and cannot walk JavaParser ASTs.
Both AST representations are retained in `MvelCompilationUnit`.

### Relationship to Existing Interpreter

| Concern | Expression-mode (existing) | File-mode (new) |
|---------|---------------------------|-----------------|
| Entry point | `InterpretedEvaluator` | `MvelFileInterpreter` |
| Parsing | `Antlr4MvelParser.parseExpressionAsAntlrAST()` | Shared front-end (ANTLR4 → JavaParser → type check) |
| Class handling | `InterpretedClass` via `visitLocalTypeDeclaration` | `InterpretedClass` via top-level type declarations |
| Class naming | `org/mvel3/script<N>/<Name>` (synthetic) | `com/example/service/PayrollService` (FQN) |
| Cross-class refs | Scoped to EvalContext.localClasses | Project-level registry + shared ClassLoader |
| ClassFilter | `EvalContext.checkMember()` + `resolveClass()` | Same — verify coverage at all three spec points |
| Schema types | MetaModel + TraitViewPropertyResolver | Same — no companion types in interpreter mode |
| Method body eval | `Mvel3InterpreterVisitor` | Same — reused at leaf level |

## MvelCompilationUnit Extension

`MvelCompilationUnit` gains an optional ANTLR4 parse tree field:

```java
public record MvelCompilationUnit(
        Path mvelFile,
        String packageName,
        CompilationUnit ast,                           // JavaParser (transpile backend)
        Mvel3Parser.CompilationUnitContext antlrTree,   // ANTLR4 (interpreter backend)
        Set<String> referencedSchemaTypes
) {}
```

The `TwoPassCompiler` already has the ANTLR4 tree as its first parsing step
(ANTLR4 → `Mvel3ToJavaParserVisitor` → JavaParser AST). Retaining it is a
one-line change. The transpile backend ignores `antlrTree`; the interpreter
backend ignores `ast`.

## InterpretedClass Modifications

### FQN Package Support

`InterpretedClass` currently generates synthetic internal names:
```java
this.internalName = "org/mvel3/script" + COUNTER.incrementAndGet() + "/" + simpleName;
```

For file-mode, the caller passes the FQN internal name:
```java
// New constructor parameter
InterpretedClass(String fqnInternalName, Mvel3Parser.ClassDeclarationContext declaration, ...)
```

When `fqnInternalName` is provided, `InterpretedClass` uses it directly
instead of generating a synthetic name. Expression-mode continues to use
synthetic names (backward compatible).

### ClassLoader Integration

`InterpretedClass.Loader` currently creates an isolated ClassLoader per class.
For file-mode, `MvelFileInterpreter` provides a shared `ClassLoader` that
all `InterpretedClass` instances register into. This enables cross-class
FQN references — `PayrollService` can reference `StockReport` by its real
FQN because they share a ClassLoader.

The shared ClassLoader is a `ByteArrayClassLoader` (or equivalent) that
accumulates class definitions as `InterpretedClass` instances are created.
Classes become visible to each other as they are defined — no ordering
constraint needed because the front-end has already verified type
correctness.

## MvelFileInterpreter

### Internal Structure

```java
public class MvelFileInterpreter {

    private final ProjectCompilationResult compilationResult;
    private final ClassFilter classFilter;
    private final Map<String, InterpretedClass> classRegistry;
    private final ClassLoader sharedLoader;
    private final EvalContext projectContext;
}
```

Constructed via `new MvelFileInterpreter(result, classFilter)`. No builder
— the constructor takes the two required inputs directly.
```

### Interpretation Pipeline

For each `MvelCompilationUnit` in the compilation result:

1. **Extract ANTLR4 tree** — `unit.antlrTree()` provides
   `CompilationUnitContext`

2. **Resolve package** — `unit.packageName()` from front-end (already
   extracted during Pass 1)

3. **Process imports** — walk `importDeclaration` nodes. Each import is
   checked against `ClassFilter` via `EvalContext.resolveClass()` (which
   already enforces ClassFilter). Blocked imports produce
   `ClassFilterViolation`

4. **Process top-level type declarations** — walk `typeDeclaration` nodes.
   For each class/record/interface declaration:
   - Compute FQN internal name: `packageName.replace('.', '/') + "/" + simpleName`
   - Create `InterpretedClass` with FQN internal name
   - Register in `classRegistry` and `sharedLoader`
   - Register in `projectContext` as a known type

5. **Static initializers** — run after all classes are registered (so
   cross-class references in static initializers resolve)

### Project-Level EvalContext

A root `EvalContext` for the project, configured with:
- `ClassFilter` — the user-provided filter
- `MetaModel` — from `ProjectCompilationResult.metaModel()`
- `ClassLoader` — the shared ClassLoader containing all interpreted classes
- Import table — resolved from each file's import declarations
- Class registry — all interpreted classes discoverable by FQN

Per-file `EvalContext` instances inherit from the project context and add
file-specific imports. Per-class `ClassScope` instances (existing) provide
field/method access within class bodies.

### Public API

```java
// From MvelProjectCompiler
ProjectCompilationResult result = MvelProjectCompiler.builder()
    .sourceRoot(path)
    .mode(CompilationMode.INTERPRETED)
    .classFilter(ClassFilter.SAFE_PRESET)
    .metaModel(metaModel)
    .build().compile();

// Create interpreter from compilation result
MvelFileInterpreter interpreter = new MvelFileInterpreter(result, classFilter);

// Get real JVM classes — usable as normal Java
Class<?> serviceClass = interpreter.loadClass("com.example.service.PayrollService");
Object service = serviceClass.getConstructor().newInstance();

// Method invocation is normal Java reflection
Method method = serviceClass.getMethod("calculateBonus", Object.class);
Object bonus = method.invoke(service, employee);

// Or via convenience method
Object bonus = interpreter.invoke("com.example.service.PayrollService",
                                   "calculateBonus", employee);
```

Since `InterpretedClass` generates real JVM classes, `instanceof` works,
interfaces can be cast to, and schema-typed parameters flow through the
MetaModel/DataAccessor path as in expression mode.

## ClassFilter Enforcement

### Existing Coverage

`EvalContext` already enforces ClassFilter at two levels:

1. **`checkMember()`** (line 340) — called from `Mvel3InterpreterVisitor`
   at ~8 call sites for method calls and property access. Checks the
   declaring class of a method/field against the ClassFilter.

2. **`resolveClass()`** (line 399) — called on class resolution including
   import handling and `new` expressions. Rejects classes that don't pass
   the ClassFilter.

### Verification Required

Stage 3 must verify that the three spec-required enforcement points are
fully covered:

| Enforcement point | Existing coverage | Gap |
|-------------------|-------------------|-----|
| Method calls | `checkMember()` on method invoke — covered | Verify receiver's declaring class is checked for all dispatch paths (direct call, super call, interface call) |
| Object instantiation | `resolveClass()` on `new` expression — covered | Verify constructor invocation also checks declaring class |
| Import resolution | `resolveClass()` on import — covered | Verify file-mode import processing goes through `resolveClass()` |

If gaps are found during implementation, they are fixed in `EvalContext`
(benefiting both expression-mode and file-mode).

### Schema Types and ClassFilter

Schema types in interpreter mode are resolved via `MetaModel.getType()` →
`TypeDescriptor`, not via Java class loading. No companion interfaces are
generated. ClassFilter does not apply to schema types — they are MVEL
constructs, not Java classes. Property access on schema types goes through
`MetaModel` + `DataAccessor`, not reflection.

This is consistent with the #619 spec: "Interpreter: Resolves schema types
directly from the MetaModel via TypeDescriptor. Property access through
MetaModel + DataAccessor. No companion types needed."

### Defense-in-Depth Limitations

ClassFilter is defense-in-depth, not a security boundary. The interpreter
inherits the same limitation documented in `ClassFilter.java`: it cannot
intercept `Class.forName()` or other reflective access. For the LLM sandbox
use case, ClassFilter prevents accidental misuse of restricted APIs in
generated code — it does not sandbox malicious code.

## Testing Strategy

### Parity Verification

The core testing requirement: every file-mode test runs in both compiled
and interpreted modes with identical observable behavior. Parity tests
compare return values, side effects, exception types and messages, property
access results.

```java
@ParameterizedTest
@EnumSource(CompilationMode.class)
void crossFileMethodCall(CompilationMode mode) {
    ProjectCompilationResult result = MvelProjectCompiler.builder()
        .sourceRoot(projectRoot("inventory"))
        .mode(mode)
        .build().compile();

    assertThat(result.hasErrors()).isFalse();

    // Execute and verify — same assertions for both modes
    Object warehouse = instantiate(result, mode, "com.example.inventory.Warehouse");
    Object report = invoke(warehouse, "generateReport");
    assertThat(report).isNotNull();
    assertThat(invoke(report, "getTotalItems")).isEqualTo(42);
}
```

### ClassFilter Enforcement Tests

Tests that verify ClassFilter blocks access in interpreter mode:

| Scenario | Expected |
|----------|----------|
| Method call on blocked class | `ClassFilterViolation` before execution |
| `new BlockedClass()` | `ClassFilterViolation` on instantiation |
| `import blocked.package.Class` | `ClassFilterViolation` on import resolution |
| Schema type property access | Allowed — not subject to ClassFilter |
| Method call on allowed class | Succeeds normally |
| `Class.forName("blocked.Class")` | Succeeds (known limitation — defense-in-depth, not security boundary) |

### Test Projects

Reuse the themed test projects defined in the #619 spec (`hospital/`,
`inventory/`, `circular/`, `schema-hierarchy/`, `mixed-sources/`,
`error-cases/`). Each project runs through both compilation modes via
the parity test harness.

Additional test project for ClassFilter:

| Project | What it tests |
|---------|--------------|
| `sandbox/` | LLM-generated code — `.mvel` classes calling allowed and blocked APIs. Verifies ClassFilter enforcement at all three points. Schema type access remains unrestricted. |

## Implementation Scope

### New Classes

- `MvelFileInterpreter` — coordinator: walks compilation units, creates
  InterpretedClass instances, manages project-level registry
- `CompilationMode` enum — `COMPILED`, `INTERPRETED` (new — does not exist yet)

### Modified Classes

- `MvelCompilationUnit` — add `antlrTree` field (ANTLR4 parse tree)
- `TwoPassCompiler` — retain ANTLR4 parse tree in compilation unit
- `InterpretedClass` — add FQN internal name constructor parameter,
  shared ClassLoader support
- `MvelProjectCompiler.Builder` — add `mode()` and `classFilter()` methods
- `EvalContext` — verify and extend ClassFilter coverage if gaps found

### Not Changed

- `Mvel3InterpreterVisitor` — reused as-is for method body interpretation
- `ClassFilter` / `ClassFilterValidator` — no changes needed
- `MetaModel` / `TypeDescriptor` / `DataAccessor` — reused as-is
- Expression-mode interpreter — backward compatible

## References

- `docs/specs/issue-619-mvel-file-support/2026-12-26-mvel-file-support-design.md` — parent spec (Stage 3 section)
- `mvel3-core/src/main/java/org/mvel3/interpreter/InterpretedClass.java` — existing class declaration infrastructure
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java` — ANTLR4 AST interpreter
- `mvel3-core/src/main/java/org/mvel3/interpreter/EvalContext.java` — scoped variable store with ClassFilter
- `mvel3-core/src/main/java/org/mvel3/ClassFilter.java` — class access filter interface
- `mvel3-compiler/src/main/java/org/mvel3/compiler/MvelProjectCompiler.java` — project compilation API
- `mvel3-compiler/src/main/java/org/mvel3/compiler/MvelCompilationUnit.java` — compilation unit record
- `mvel3-compiler/src/main/java/org/mvel3/compiler/ProjectCompilationResult.java` — front-end output
- mvel/mvel#619 — parent issue (file-mode compilation)
- mvel/mvel#735 — this issue
