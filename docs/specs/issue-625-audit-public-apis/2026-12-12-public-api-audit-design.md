# Public API Audit — Design Document

**Issue:** mvel/mvel#625
**Date:** 2026-12-12
**Status:** Draft — findings to be implemented iteratively

## Context

MVEL3 is pre-release (v3.0.0-alpha1). The public compilation/execution API was designed
organically as the transpiler architecture evolved. With file mode (#619) coming and the
API surface expanding, this audit establishes a clean baseline.

The audit is iterative: Tier 1 (clear wins) lands first, Tier 2 (moderate design choices)
follows as the shape becomes clearer, and Tier 3 (harder redesigns) is informed by what
Tier 1-2 reveals.

## Audit Dimensions

### 1. API Surface Hygiene — Implementation Leaking Into Public API

`MVEL.java` is the primary entry point but ~20 of its methods are transpiler runtime
helpers called by generated code, not by users:

- `postIncrementMap`/`postDecrementMap` (8 overloads: int/long/double/float)
- `postIncrementList`/`postDecrementList` (8 overloads)
- `putMap`, `setList` — assignment helpers for generated code
- `getTypeMap` — infers `Type` from runtime values, implementation detail of `compileExpression`
- `containsBlockSemicolon` — package-private heuristic

A new user opening `MVEL.java` sees `postDecrementMap(Map, String, float)` next to
`eval()`. This kills discoverability.

**Proposal:** Move all runtime helpers to a package-private class (e.g. `MvelRuntime`).
Generated code references them by FQN — straightforward move.

Additionally, `MapEvaluator`, `ArrayEvaluator`, and `PojoEvaluator` appear to be legacy
interfaces superseded by `Evaluator<C,W,O>`. Confirm and remove.

`MVEL.content(String)` creates a builder but ignores the content string entirely
(MVEL.java:52-55). Broken or vestigial — remove.

### 2. Type Safety — Raw Types Throughout Public API

Raw types are pervasive:

- `MVEL.pojo(Class cls)` — raw `Class`, not `Class<C>`
- `Declaration.of()` factory methods return raw `Declaration` instead of `Declaration<Y>`
- `Type.MAP` is `Type<Map>` (raw Map), `Type.LIST` is `Type<List>` (raw List)
- `MVELBuilder.WithBuilder.out(Class cls)` — raw `Class`
- `MVELBuilder.OutBuilder` constructors — raw types
- `ContentBuilder` returns raw `MVELBuilder` from `expression()` and `block()`
- `compileListBlock` takes `Class outClass` (raw) in one overload, `Class<R>` in another

Users get unchecked cast warnings constantly, and the compiler can't catch type mismatches
between context type and `eval()` arguments.

**Proposal:** Systematic raw-type cleanup. Mechanical, no design decisions.

### 3. Context Population Ergonomics

This is the central ergonomic problem. Setting up a compilation requires manually
wiring imports, type declarations, ClassManager, and ClassLoader.

**Today (MapContextTest):**
```java
Map<String, Type<?>> types = new HashMap<>();
types.put("foo", Type.type(Foo.class));
types.put("bar", Type.type(Bar.class));

MVEL mvel = new MVEL();
Evaluator<Map<String, Object>, Void, String> evaluator =
    mvel.compileMapExpression("foo.getName() + bar.getName()",
        String.class, getImports(), types);
```

**Today (PojoContextTest):**
```java
CompilerParameters<ContextCamelCase, Void, String> evalInfo = MVEL
    .<ContextCamelCase>pojo(ContextCamelCase.class,
            Declaration.of("foo", Foo.class),
            Declaration.of("bar", Bar.class))
    .<String>out(String.class)
    .expression("foo.getName() + bar.getName()")
    .classManager(new ClassManager())
    .imports(getImports())
    .build();

MVEL mvel = new MVEL();
Evaluator<ContextCamelCase, Void, String> evaluator = mvel.compile(evalInfo);
```

Pain points:
- **Redundant POJO declarations** — `ContextCamelCase` already has `getFoo()` returning
  `Foo`. The user re-declares what the class already knows via reflection.
- **Manual imports every time** — every test has a `getImports()` helper building the same
  `Set<String>` of `java.util.List`, `ArrayList`, `HashMap`, `Map`, `BigDecimal`.
  Standard library types should be imported by default.
- **Explicit ClassManager** — `new ClassManager()` every single time. Should default.
- **`.build()` then `mvel.compile()`** — two steps where `.compile()` already exists on
  the builder.
- **`Declaration.of("foo", Foo.class)`** — verbose for the common case.

**What it could look like:**
```java
// POJO — introspect the class, no manual declarations
var eval = MVEL.pojo(ContextCamelCase.class)
    .out(String.class)
    .expression("foo.getName() + bar.getName()")
    .compile();

// Map — concise var declarations
var eval = MVEL.map()
    .var("foo", Foo.class)
    .var("bar", Bar.class)
    .out(String.class)
    .expression("foo.getName() + bar.getName()")
    .compile();
```

**Existing helpers:** `MVEL.getTypeMap(Map<String,?>)` and `inferGenerics()` already solve
the "infer from values" case. `Declaration.from(Map<String,Type<?>>)` converts a type map
to declarations. These cover the MVEL2-compatibility path. The typed compilation path
(MVEL3's core value proposition) still needs convenience work.

### 4. Generics String Design — Preserve and Improve Ergonomics

The `Type<T>` class stores generics as a `String` field (e.g. `"<Foo>"`, `"<String, Foo>"`).
`getCanonicalGenericsName()` concatenates `clazz.getCanonicalName() + generics`, producing
a full Java type string like `"java.util.List<Foo>"` that JavaParser can parse.

This design is correct and essential — Java's type system erases generics at runtime, so
there's no way to express `List<Foo>` as a `Class<?>`. The string bypass sidesteps erasure,
giving the in-memory javac full generic type checking and the symbol solver code completion
on elements.

The user-facing ergonomics are rough:
```java
// Simple (Foo is imported)
Type.type(List.class, "<Foo>")

// FQCN required
Type.type(List.class, "<" + Foo.class.getCanonicalName() + ">")

// Full incantation
Declaration.of("foos", Type.type(List.class, "<" + Foo.class.getCanonicalName() + ">"))
```

**Proposal:** Add `Type.of()` factory overloads that accept a mix of `String` and `Class<?>`
for type parameters. Each type parameter can be either a `Class` (auto-converted to its
canonical name) or a `String` (for nested/complex generics):
```java
Type.of(List.class, Foo.class)                    // → Type(List.class, "<org.mvel3.Foo>")
Type.of(Map.class, String.class, Foo.class)       // → Type(Map.class, "<java.lang.String, org.mvel3.Foo>")
Type.of(List.class, "Map<String, Foo>")            // → Type(List.class, "<Map<String, Foo>>") — nested generics
Type.of(Map.class, String.class, "List<Foo>")      // → mixed: Class + String
```

The existing `Type.type(Class, String)` raw string overload stays for full control. The
`Type.of()` variants are convenience that handles the common cases. This is additive —
doesn't change the internal representation.

### 5. Builder Flow Design

**a) Silent Void defaulting.** `WithBuilder.expression()` and `.block()` skip `.out()` and
default to `Type.VOID`. A user who forgets `.out()` gets an `Evaluator<C, Void, Void>` that
returns null — no compile error, no runtime error, just wrong behavior.

**b) Builder class hierarchy.** Four nested classes: `TypesBuilder` → `TypesBuilderCollector`
→ `WithBuilder` → `OutBuilder` → `ContentBuilder` → `MVELBuilder`. Names don't communicate
pipeline stage. `WithBuilder` is misleading — it's the stage after choosing context type.

**c) Two parallel builder paths.** `MVELBuilder.create()` is a low-level alternative that
sets fields directly. `MVEL.map/list/pojo` is the fluent path. Both produce `MVELBuilder`
instances with different initialization.

**d) Internal configuration exposed.** `generatedClassName()`, `generatedMethodName()`,
`generatedSuperName()` are for Drools' code generation, not expression users. They appear
in autocomplete next to `expression()` and `compile()`.

**e) `compile()` vs `build()`.** `MVELBuilder.compile()` returns an Evaluator.
`MVELBuilder.build()` returns `CompilerParameters` for manual compilation. Having both on
the same builder creates a split-personality API.

### 6. Evaluator Interface Design

**a) Only one `eval` method works.** `Evaluator<C,W,O>` has three default methods
(`eval(C)`, `eval(C,W)`, `evalWith(W)`), each throwing `RuntimeException("Not Implemented")`.
Only one is implemented per generated evaluator. No compile-time way to know which to call.

**b) The `W` type parameter is noise.** For the vast majority of uses, `W` is `Void`.
Every type signature becomes `Evaluator<Map<String,Object>, Void, Integer>` — the `Void`
in the middle adds visual noise.

**c) `getReadProperties()` on the evaluator.** This is expression metadata, not evaluation.
Mixing introspection with execution on the same interface is awkward.

### 7. MVEL Class Identity Crisis

`MVEL` tries to be both a static factory and an instance compiler:
- Static: `MVEL.map()`, `MVEL.list()`, `MVEL.pojo()`, `MVEL.eval()`
- Instance: `new MVEL().compileMapExpression(...)`, `MVEL.COMPILED`, `MVEL.INTERPRETED`

The static methods are the actual API. The instance methods are mostly convenience wrappers
used by Drools. The `MVEL(boolean interpreted)` constructor and instance compile methods
add confusion.

### 8. Error Quality

- `MVELBuilder.build()` throws `RuntimeException("These should be declared Void if not used")`
  — developer assertion, not a user message.
- `Evaluator` default methods throw `RuntimeException("Not Implemented")` — doesn't tell the
  user which method they should call.
- `CompilerParameters` validation is minimal — many invalid combinations only fail at
  transpile/compile time with javac errors.
- `MVELCompilationException` line/column is always 0,0 for most compilation errors.

### 9. Naming

- `CompilerParameters` — record holding the full compilation specification. "Parameters"
  undersells it; `CompilationSpec` or `CompileRequest` would better communicate completeness.
- `ContentType` (EXPRESSION vs BLOCK) — "content" is vague. `ExpressionKind` or `InputKind`.
- `ContextType.NONE` — when is there no context?
- `EvalPre` — functional interface that prepends variable extraction. Name says nothing about that.
- `Declaration` lives in `org.mvel3.transpiler.context` but is public API. Package suggests internals.

### 10. Compilation Unit / File Mode API Gap

`CompilationUnitCompilerTest` shows the pain of the whole-file compilation path:
17-argument `CompilerParameters` constructor, manual TypeSolver wiring, manual symbol solver
injection, manual rewriter traversal. With file mode (#619) coming, this needs a builder.

### 11. Test Coverage of API

`APITest` has 4 tests, all using `MVEL.eval()` with Map. No coverage of the fluent builder
path, no POJO, no List, no error cases, no batch compilation, no ClassFilter. No single
test demonstrates all three context types side by side.

## Implementation Tiers

### Tier 1 — Clear Wins (no design decisions, obviously right)

| # | Finding | Section |
|---|---------|---------|
| 1 | Move runtime helpers out of `MVEL.java` | 1 |
| 2 | Fix raw types across public API | 2 |
| 3 | Remove dead interfaces (`MapEvaluator`, `ArrayEvaluator`, `PojoEvaluator`) | 1 |
| 4 | Remove broken `MVEL.content()` | 1 |
| 5 | Default `ClassManager` and `ClassLoader` in builder | 3 |
| 6 | Default imports (`java.lang.*`, `java.util.*`) | 3 |
| 7 | Add `.var(name, class)` convenience on builder | 3 |
| 8 | Add `Type.of(Class, Class...)` factory for generics | 4 |
| 9 | Hide internal builder methods (`generatedClassName` etc.) | 5d |
| 10 | Better exception messages | 8 |
| 11 | Comprehensive `APITest` — all context types, builder and convenience APIs | 11 |

### Tier 2 — Moderate Wins (small design choices, clear value)

| # | Finding | Section |
|---|---------|---------|
| 12 | POJO introspection — `MVEL.pojo(Class)` auto-discovers getters | 3 |
| 13 | Move `Declaration` to `org.mvel3` package (or re-export) | 9 |
| 14 | `MVEL` instance vs static — resolve identity | 7 |
| 15 | Compilation unit builder for file mode | 10 |

### Tier 3 — Harder Decisions (wait for Tier 1-2 clarity)

| # | Finding | Section |
|---|---------|---------|
| 16 | `Evaluator<C,W,O>` — `W` parameter, three default-throwing methods | 6 |
| 17 | Builder class hierarchy redesign | 5 |
| 18 | `CompilerParameters` — 17-argument record, naming | 9 |
| 19 | Naming audit — `ContentType`, `ContextInfo`, `EvalPre` | 9 |

## References

- `mvel3-core/src/main/java/org/mvel3/MVEL.java` — primary entry point
- `mvel3-core/src/main/java/org/mvel3/MVELBuilder.java` — fluent builder
- `mvel3-core/src/main/java/org/mvel3/MVELCompiler.java` — compilation engine
- `mvel3-core/src/main/java/org/mvel3/Evaluator.java` — evaluation interface
- `mvel3-core/src/main/java/org/mvel3/Type.java` — type with generics hack
- `mvel3-core/src/main/java/org/mvel3/ClassManager.java` — class definition manager
- `mvel3-core/src/main/java/org/mvel3/CompilerParameters.java` — compilation spec record
- `mvel3-core/src/main/java/org/mvel3/transpiler/context/Declaration.java` — variable declaration
- `mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java` — transpiler state
- `mvel3-core/src/main/java/org/mvel3/ClassFilter.java` — class restriction policy
- `mvel3-core/src/main/java/org/mvel3/MVELBatchCompiler.java` — batch compilation
- `mvel3-core/src/test/java/org/mvel3/api/APITest.java` — minimal API tests
- `mvel3-core/src/test/java/org/mvel3/api/MapContextTest.java` — map context usage
- `mvel3-core/src/test/java/org/mvel3/api/PojoContextTest.java` — POJO context usage
- `mvel3-core/src/test/java/org/mvel3/api/ListContextTest.java` — list context usage
- `mvel3-core/src/test/java/org/mvel3/BatchCompilationTest.java` — manual batch compilation
- `mvel3-core/src/test/java/org/mvel3/CompilationUnitCompilerTest.java` — whole-file compilation
- mvel/mvel#619 — whole-file MVEL compilation (upcoming)
