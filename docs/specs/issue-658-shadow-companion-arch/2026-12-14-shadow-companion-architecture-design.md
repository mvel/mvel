# Shadow Companion Architecture — Design Spec

**Issue:** #658
**Parent:** #611 (Imperfect Reasoning Operators)
**Status:** Alpha
**Depends on:** #611 layer 1 (operator overloading, imperfect value types)

## Overview

The shadow companion architecture provides property-level imperfect metadata
for POJOs. A `Diagnosis` POJO holds crisp values (`String name`,
`int severity`); its shadow companion holds imperfect degrees per property
(`CertaintyFactor` for `name`, `Probability` for `severity`).

Access syntax: `diagnosis.name#cf` → returns the `CertaintyFactor` for the
`name` property.

## Scope

**In scope:**
- Runtime shadow layer: `Shadow`, `ShadowSchema`, `ShadowRegistry`, `Shadowed` interface
- `@Imperfect` annotation with reflective schema discovery
- `@ShadowDimension` annotation for custom dimension types
- Builder API for schema registration (third-party POJOs)
- Transpiler wiring: `#` dispatch generates shadow access code in compiled mode
- Interpreter wiring: shadow access in interpreted mode
- Read-only from MVEL expressions; write via Java API only

**Out of scope:**
- APT code generation (follow-up issue)
- `.mvel` class file support (follow-up — runtime contract is designed to support it)
- Shadow write syntax from MVEL (`diagnosis.name#cf = ...`)
- Shadow-aware `modify()` / Drools working memory integration
- Junction tree sync, null disambiguation per property
- Thread-safe / weak-referenced registry (Drools runtime concern — alpha uses single-threaded IdentityHashMap)

## Architecture

### Runtime Layer

```
┌─────────────────────────────────────────────────┐
│                  ShadowRegistry                  │
│  ┌───────────────┐  ┌────────────────────────┐  │
│  │ Schema Cache   │  │ Identity Map            │  │
│  │ Class→Schema   │  │ POJO→Shadow (fallback)  │  │
│  └───────────────┘  └────────────────────────┘  │
└─────────────────────────────────────────────────┘
         │                      │
         ▼                      ▼
┌─────────────┐       ┌─────────────────┐
│ ShadowSchema │       │     Shadow       │
│ propIndices  │       │ Object[][] vals  │
│ dimIndices   │       │ [dim][prop]      │
│ dimTypes     │       └─────────────────┘
└─────────────┘               ▲
                              │
                    ┌─────────┴──────────┐
                    │                    │
              Shadowed.shadow()    ShadowRegistry.get()
              (direct — fast)      (identity map — fallback)
```

**Index stability constraint:** Property indices are compiled into bytecode as
integer constants at transpile time. If the POJO's property set changes (a
property is added, removed, or renamed), all previously compiled MVEL expressions
that use shadow access must be recompiled. Treat compiled MVEL expressions as
build artifacts that are invalidated whenever the POJO class changes. Never
persist compiled expressions independently of the POJO version.

### Shadow

Dimension-first layout. One `Object[]` per dimension, indexed by property.

```java
package org.mvel3.shadow;

public class Shadow {
    private final ShadowSchema schema;
    private final Object[][] values; // [dimensionIndex][propertyIndex]

    public Shadow(ShadowSchema schema) {
        this.schema = schema;
        this.values = new Object[schema.dimensionCount()][schema.propertyCount()];
    }

    public Object get(int dimensionIndex, int propertyIndex) {
        return values[dimensionIndex][propertyIndex];
    }

    public void set(int dimensionIndex, int propertyIndex, Object value) {
        values[dimensionIndex][propertyIndex] = value;
    }

    public ShadowSchema schema() { return schema; }
}
```

### ShadowSchema

Computed once per class. Assigns deterministic integer indices to properties
and dimensions.

```java
package org.mvel3.shadow;

public class ShadowSchema {
    private final Class<?> pojoClass;
    private final String[] propertyNames;    // index → name
    private final Map<String, Integer> propertyIndex; // name → index
    private final String[] dimensionTags;    // index → tag ("cf", "prob")
    private final Map<String, Integer> dimensionIndex; // tag → index
    private final Class<?>[] dimensionTypes; // index → type (CertaintyFactor.class)

    public Class<?> pojoClass() { return pojoClass; }
    public int propertyCount() { return propertyNames.length; }
    public int dimensionCount() { return dimensionTags.length; }
    public int propertyIndex(String name) {
        Integer idx = propertyIndex.get(name);
        if (idx == null) {
            throw new IllegalArgumentException(
                "Unknown property '" + name + "' on " + pojoClass.getName() +
                ". Valid properties: " + String.join(", ", propertyNames));
        }
        return idx;
    }

    public int dimensionIndex(String tag) {
        Integer idx = dimensionIndex.get(tag);
        if (idx == null) {
            throw new IllegalArgumentException(
                "Unknown dimension tag '" + tag + "' on " + pojoClass.getName() +
                ". Valid tags: " + String.join(", ", dimensionTags));
        }
        return idx;
    }

    public boolean hasDimension(String tag) { return dimensionIndex.containsKey(tag); }
    public boolean hasProperty(String name) { return propertyIndex.containsKey(name); }

    public static ShadowSchema fromClass(Class<?> clazz) { ... }
    public static Builder builder(Class<?> clazz) { return new Builder(clazz); }
}
```

**Index assignment algorithm:**

- **Records:** `Class.getRecordComponents()` declaration order (JVM-specified).
  Record types are final in Java — cannot be extended, so hierarchy traversal
  is not relevant.

- **Non-record POJOs:** Enumerate all MVEL-accessible property names by scanning
  the full class hierarchy (via `Class.getMethods()` and `Class.getFields()`).
  Property names are derived as follows:
  1. For each public method reachable via `getMethods()`: if name starts with
     `get` (at least one char follows), strip prefix and lowercase first letter
     → property name. If name starts with `is` (boolean/Boolean return type),
     strip prefix and lowercase first letter → property name.
  2. For each public no-arg, non-void, non-static method reachable via
     `getMethods()` whose name does NOT start with `get` or `is`, and is NOT
     a standard `Object` method (`toString`, `hashCode`, `getClass`, `notify`,
     `notifyAll`, `wait`): method name → property name. This covers non-record
     classes that use accessor-style methods without the `get`/`is` prefix
     (e.g., `public String name()` instead of `public String getName()`).
  3. For each public instance field reachable via `getFields()`: field name →
     property name.
  4. Static fields and static methods are excluded.
  5. When multiple resolution paths produce the same property name, the first
     match wins in this priority order: `get`/`is`-prefixed getter →
     non-prefixed method → field (consistent with `ReflectivePropertyResolver`
     resolution order).
  6. The resulting property name set is sorted alphabetically. This ordering is
     the canonical index assignment.

  This definition precisely matches MVEL's existing runtime property resolution
  (`ReflectivePropertyResolver`), which tries `get` + capitalised, `is` +
  capitalised, exact method name, then public field — ensuring that compile-time
  indices remain valid at evaluation time.

### ShadowRegistry

Schema cache + identity map for the fallback path.

```java
package org.mvel3.shadow;

public class ShadowRegistry {
    private final Map<Class<?>, ShadowSchema> schemas = new HashMap<>();
    private final IdentityHashMap<Object, Shadow> shadows = new IdentityHashMap<>();

    public void register(ShadowSchema schema) {
        schemas.put(schema.pojoClass(), schema);
    }

    public ShadowSchema schemaFor(Class<?> clazz) {
        return schemas.get(clazz);
    }

    public void attach(Object pojo, Shadow shadow) {
        shadows.put(pojo, shadow);
    }

    /**
     * Returns the shadow attached to this POJO instance.
     * @throws ShadowNotAttachedException if no shadow has been attached via attach()
     */
    public Shadow get(Object pojo) {
        Shadow shadow = shadows.get(pojo);
        if (shadow == null) {
            throw new ShadowNotAttachedException(
                "No shadow attached to instance of " + pojo.getClass().getName() +
                " — call registry.attach(pojo, shadow) before evaluation");
        }
        return shadow;
    }
}
```

**Contract:** `ShadowRegistry.get(pojo)` never returns `null`. If no shadow has
been attached, it throws `ShadowNotAttachedException` — a typed exception that
gives the caller an actionable error. Silent null return would mask configuration
errors (forgot to call `attach()`).

```java
package org.mvel3.shadow;

public class ShadowNotAttachedException extends RuntimeException {
    public ShadowNotAttachedException(String message) { super(message); }
}
```

**Alpha limitations:** Single-threaded, strong references. Future Drools
integration will require `ConcurrentHashMap` with identity semantics and
weak-keyed references for GC safety.

### Shadowed Interface

Fast path for POJOs that can expose their shadow directly.

```java
package org.mvel3.shadow;

public interface Shadowed {
    Shadow shadow();
}
```

The transpiler checks at transpile time whether the POJO type implements
`Shadowed`. If yes, generates `pojo.shadow().get(dim, prop)`. If no,
generates `__shadowRegistry.get(pojo).get(dim, prop)` (using the injected
registry field on the generated evaluator class).

The interpreter performs the same check at runtime, cached per class after
first access.

### @Imperfect Annotation

```java
package org.mvel3.shadow;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Imperfect {
    boolean certainty() default false;   // sugar for CertaintyFactor.class in dimensions
    boolean probability() default false; // sugar for Probability.class in dimensions
    Class<?>[] dimensions() default {};  // custom types — must carry @ShadowDimension
}
```

**Built-in dimension mapping:**

| Attribute | Tag | Type |
|-----------|-----|------|
| `certainty` | `cf` | `CertaintyFactor` |
| `probability` | `prob` | `Probability` |

**Dimension resolution — two paths, one output:**

`ShadowSchema.fromClass()` resolves dimensions to `(tag, type)` pairs via two
distinct mechanisms. The output is the same — an ordered list of (tag, type)
pairs — but the resolution path differs between built-in and custom types:

1. **Built-in flags** (`certainty`, `probability`): hard-coded mappings inside
   `ShadowSchema.fromClass()`. `certainty = true` directly produces
   `(tag="cf", type=CertaintyFactor.class)`. `probability = true` directly
   produces `(tag="prob", type=Probability.class)`. No annotation is read from
   these types — the mapping is defined by the shadow schema builder, not by
   the imperfect value types themselves. This avoids a dependency from
   `org.mvel3.imperfect` (layer 1) to `org.mvel3.shadow` (layer 2).

2. **Custom dimension types** (via `Class<?>[] dimensions()`): must carry
   `@ShadowDimension` on the type declaration. `ShadowSchema.fromClass()` reads
   this annotation via reflection to discover the tag; throws
   `IllegalArgumentException` if absent.

Both paths produce `(tag, type)` pairs. These pairs are merged, checked for
duplicate tags (throws `IllegalArgumentException`), sorted by tag
alphabetically, and assigned dimension indices.

`CertaintyFactor` and `Probability` do NOT carry `@ShadowDimension` —
intentionally. These are layer 1 imperfect value types that predate the
shadow system. Their tag mappings are shadow-system concerns, defined in
the shadow schema builder as built-in knowledge.

**`@ShadowDimension` annotation:**

```java
package org.mvel3.shadow;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ShadowDimension {
    String value(); // the dimension tag, e.g. "bm" for belief mass
}

// Usage:
@ShadowDimension("bm")
public class BeliefMass { ... }
```

Validated at schema registration time, not at annotation compilation — but
earlier and more actionable than a field-name convention, and IDEs can
navigate to the annotation definition.

### Builder API

For third-party POJOs that can't be annotated:

```java
ShadowSchema schema = ShadowSchema.builder(Diagnosis.class)
    .property("name").property("severity").property("status")
    .dimension("cf", CertaintyFactor.class)
    .dimension("prob", Probability.class)
    .build();
registry.register(schema);
```

**Builder ordering and validation:** Properties and dimensions may be declared
in any order. At `build()` time:

- **Properties:** The builder determines canonical order itself — alphabetical
  for non-records, `Class.getRecordComponents()` order for records. Validates
  that each declared property name actually exists on the POJO (via reflection,
  using MVEL's property resolution rules: getter, non-prefixed accessor, or
  public field); throws `IllegalArgumentException` for unresolvable names.

- **Dimensions:** The builder sorts dimensions alphabetically by tag at
  `build()` time, matching `fromClass()` ordering. Duplicate tags throw
  `IllegalArgumentException` (e.g., `.dimension("cf", CertaintyFactor.class)
  .dimension("cf", Probability.class)` fails at `build()`).

The caller never needs to know or enforce canonical ordering for either
properties or dimensions.

### Reflective Registration

For annotated POJOs:

```java
ShadowSchema schema = ShadowSchema.fromClass(Diagnosis.class);
registry.register(schema);
```

Reads `@Imperfect` annotation, enumerates bean properties in canonical order,
builds the schema. One-off reflection cost, cached thereafter.

**Precondition:** `fromClass()` requires the class to carry `@Imperfect`.
If the annotation is absent, it throws `IllegalArgumentException`:
`"Class X does not carry @Imperfect — use ShadowSchema.builder() for unannotated types."`
This applies to both direct API calls and auto-discovery paths.

## Transpiler Wiring

### HashTag Dispatch — Priority 0: Shadow Access

Added as the first check in the `HashTagExpr` case of
`MVELToJavaRewriter.rewriteNode()`, **before** the call to
`rewriteNode(hashTag.getExpression())`. This is critical: shadow detection
uses the original pre-rewrite AST to identify the receiver type and property
name. After `rewriteNode(inner)` runs, the inner expression may have been
rewritten into a different form.

The existing pipeline calls `rewriteNode(hashTag.getExpression())` as its
first action. Shadow detection intercepts before that point, then falls through
to the existing pipeline if shadow access does not apply.

**Detection logic:**
1. Extract the inner expression (the part before `#`) from `hashTag.getExpression()`
   using the **original, pre-rewrite AST**
2. Determine the inner expression kind:
   - `FieldAccessExpr` (e.g., `diagnosis.name`): receiver = `diagnosis`, property = `name`
   - `MethodCallExpr` with no args (e.g., `diagnosis.getName()`): receiver = `diagnosis`,
     property derived from getter name
   - `NameExpr` (e.g., bare `name` in a POJO context evaluator): receiver = the implicit
     context POJO, property = the name
   - Otherwise: not a shadow candidate → fall through to existing pipeline
3. Resolve the receiver's type (e.g., `Diagnosis`) from `TranspilerContext`
4. Look up `ShadowSchema` for that type — two sources, tried in order:
   a. `TranspilerContext.getShadowRegistry()` (if a `ShadowRegistry` was provided)
   b. **Auto-discovery:** if no registry or no schema in registry for this type,
      check if the receiver type carries `@Imperfect`. If yes, call
      `ShadowSchema.fromClass(receiverType)` at transpile time. The POJO class
      is available on the compilation classpath (the transpiler resolved its
      type in step 3). Cache the auto-discovered schema in `TranspilerContext`
      for reuse within the same compilation unit.
5. Check if the tag matches a declared dimension name in the schema
6. If all match → generate shadow access code
7. If any fail → fall through to existing pipeline (which calls `rewriteNode(inner)`)

**Auto-discovery and runtime paths:** When auto-discovery succeeds and the POJO
implements `Shadowed`, the generated code uses `pojo.shadow().get(dim, prop)` —
no registry is needed at runtime. When auto-discovery succeeds but the POJO does
NOT implement `Shadowed`, the generated code uses `__shadowRegistry.get(pojo)`
and a `ShadowRegistry` must be provided at runtime for the identity map. The
transpiler emits a compile-time error if no registry is provided and the POJO
doesn't implement `Shadowed` (the identity map has no alternative source).

**Generated code (Shadowed path):**
```java
// diagnosis.name#cf →
((CertaintyFactor) diagnosis.shadow().get(0, 0))
```

**Generated code (registry path):**
```java
// diagnosis.name#cf →
((CertaintyFactor) __shadowRegistry.get(diagnosis).get(0, 0))
```

The dimension index and property index are resolved to `int` constants at
transpile time. The cast to the dimension type provides compile-time safety.
`__shadowRegistry` is a `private final ShadowRegistry` field on the generated
evaluator class (see §Generated Evaluator Class below).

### Generated Evaluator Class

When context-scoped registries are present in `CompilerParameters`, the
generated evaluator class gains constructor parameters and fields. Each
registry is added independently and conditionally, following the existing
`OperatorRegistry` pattern:

```java
// Generated class (sketch — both OperatorRegistry and ShadowRegistry present):
public class Diagnosis_Eval_xyz implements Evaluator<Diagnosis, Void, CertaintyFactor> {
    private final OperatorRegistry __operators;
    private final ShadowRegistry __shadowRegistry;

    public Diagnosis_Eval_xyz(OperatorRegistry __operators, ShadowRegistry __shadowRegistry) {
        this.__operators = __operators;
        this.__shadowRegistry = __shadowRegistry;
    }

    public CertaintyFactor eval(Diagnosis diagnosis) {
        return ((CertaintyFactor) __shadowRegistry.get(diagnosis).get(0, 0));
    }
}
```

**Constructor parameter order:** `MVELTranspiler` adds parameters in a fixed,
deterministic order: `OperatorRegistry` first (if `hasManagedOperators()`),
`ShadowRegistry` second (if `shadowRegistry() != null`). The generated class
has exactly one constructor whose signature reflects which registries are
present. This produces four possible constructor shapes:

| Operators | Shadows | Constructor |
|---|---|---|
| No | No | `()` |
| Yes | No | `(OperatorRegistry)` |
| No | Yes | `(ShadowRegistry)` |
| Yes | Yes | `(OperatorRegistry, ShadowRegistry)` |

**Instantiation:** `MVELCompiler.compileEvaluator()` builds the constructor
arguments dynamically and uses reflective constructor lookup:

```java
List<Class<?>> ctorTypes = new ArrayList<>();
List<Object> ctorArgs = new ArrayList<>();
if (info.operatorRegistry() != null && info.operatorRegistry().hasManagedOperators()) {
    ctorTypes.add(OperatorRegistry.class);
    ctorArgs.add(info.operatorRegistry());
}
if (info.shadowRegistry() != null) {
    ctorTypes.add(ShadowRegistry.class);
    ctorArgs.add(info.shadowRegistry());
}
Constructor<Evaluator<C,W,O>> ctor = evaluatorDefinition.getConstructor(
    ctorTypes.toArray(Class[]::new));
evaluator = ctor.newInstance(ctorArgs.toArray());
```

This replaces the existing two-overload pattern and scales to any future
registries without combinatorial explosion.

### CompilerParameters Integration

`CompilerParameters` is a Java record. `shadowRegistry` is added as the 18th
record component:

```java
public record CompilerParameters<T, K, R>(
    ContextType contextType,
    ClassLoader classLoader,
    ClassManager classManager,
    Set<String> imports,
    Set<String> staticImports,
    Type<R> outType,
    Declaration<T> contextDeclaration,
    List<Declaration> variableDeclarations,
    Declaration<K> withDeclaration,
    ContentType contentType,
    String expression,
    String generatedClassName,
    String generatedMethodName,
    String generatedSuperName,
    ClassFilter classFilter,
    Set<Class<?>> operatorClasses,
    org.mvel3.operator.OperatorRegistry operatorRegistry,
    org.mvel3.shadow.ShadowRegistry shadowRegistry    // 18th component
) { ... }
```

`MVELBuilder` gains a `shadowRegistry` field and setter (like `operatorRegistry`).
`build()` passes it as the 18th positional argument; `null` when not configured.
`TranspilerContext` reads `evaluatorInfo.shadowRegistry()` via the auto-generated
record accessor.

### MVELBuilder Integration

```java
Object result = MVEL.pojo(Diagnosis.class)
    .shadowRegistry(registry)
    .imports("org.mvel3.imperfect.CertaintyFactor")
    .compile("name#cf")
    .eval(diagnosis);
```

## Interpreter Wiring

The shadow registry follows the same wiring chain as the existing
`FuzzySetProvider` pattern:

**Step 1 — `InterpretedEvaluator`** gains a `private ShadowRegistry shadowRegistry`
field, wired via a `withShadowRegistry(ShadowRegistry)` method:

```java
public InterpretedEvaluator<C, W, O> withShadowRegistry(ShadowRegistry registry) {
    this.shadowRegistry = registry;
    return this;
}
```

**Step 2 — `MVELBuilder.compile()` and `compile(Mode.INTERPRETED)`** wire the
registry from the **builder's own field**, not from `CompilerParameters`.
Both interpreted paths create a bare `InterpretedEvaluator(content)` and
return it immediately — `build()` is never called, `CompilerParameters` is
never constructed:

```java
public Evaluator<C, W, O> compile(Mode mode) {
    if (mode == Mode.INTERPRETED) {
        InterpretedEvaluator<C,W,O> eval = new InterpretedEvaluator<>(content, imports);
        if (shadowRegistry != null) eval.withShadowRegistry(shadowRegistry);
        if (fuzzySetProvider != null) eval.withFuzzySetProvider(fuzzySetProvider);
        return eval;
    }
    return compile(build());
}
```

**Step 3 — `InterpretedEvaluator.eval()`** wires the registry from its own
field to `EvalContext`, mirroring the `fuzzySetProvider` wiring at
`InterpretedEvaluator.java:39-41`:

```java
@Override
public O eval(C context) {
    EvalContext evalCtx = new EvalContext((Map<String, Object>) context,
                                          List.of(...), imports);
    if (fuzzySetProvider != null) evalCtx.withFuzzySetProvider(fuzzySetProvider);
    if (shadowRegistry != null) evalCtx.withShadowRegistry(shadowRegistry);
    return (O) new Mvel3InterpreterVisitor(expression).evaluate(tree, evalCtx);
}
```

**Step 4 — `EvalContext`** gains a `ShadowRegistry` field:

```java
private ShadowRegistry shadowRegistry;

public EvalContext withShadowRegistry(ShadowRegistry registry) {
    this.shadowRegistry = registry;
    return this;
}

public ShadowRegistry getShadowRegistry() {
    if (shadowRegistry != null) return shadowRegistry;
    return parent != null ? parent.getShadowRegistry() : null;
}
```

The parent-chain lookup mirrors `getFuzzySetProvider()` (`EvalContext.java:107-108`),
ensuring the registry is visible in nested evaluation contexts.

**Step 5 — `Mvel3InterpreterVisitor.visitHashTagExpression()`** accesses the
registry via `evalContext.getShadowRegistry()`, not a field on the visitor
(the visitor has only `expression`, `evalContext`, and `withTarget` fields).

The interpreter handles shadow access in `visitHashTagExpression()`. The
existing code fully evaluates the inner expression before inspecting the tag
(`Object result = visit(ctx.expression())`). For shadow access this is
destructive: `diagnosis.name` evaluates to `"flu"` (a String), and the
receiver (`diagnosis`) is irretrievably lost.

Shadow detection must run **before** `visit(ctx.expression())`, by
inspecting the ANTLR parse tree structurally:

1. **Before calling `visit(ctx.expression())`**, inspect `ctx.expression()`
   to determine if the inner expression is a property access:

   - `MemberReferenceExpressionContext` (e.g., `diagnosis.name`): extract the
     receiver sub-expression (`ctx.expression()` of the member ref) and the
     property name (the identifier). Evaluate only the receiver via
     `visit(receiverCtx)`.
   - `PrimaryExpressionContext` with just an identifier (e.g., bare `name` in
     a POJO context evaluator): property name = the identifier text, receiver
     = the implicit context POJO from `EvalContext`.
   - Otherwise: not a shadow candidate → fall through to `visit(ctx.expression())`
     and proceed with the existing pipeline.

2. Resolve the receiver object's class. Check for a `ShadowSchema`:
   a. If `evalContext.getShadowRegistry() != null`, check
      `evalContext.getShadowRegistry().schemaFor(clazz)`
   b. If no schema from the registry, check if the class carries `@Imperfect`
      and call `ShadowSchema.fromClass(clazz)` (cached per-class after first
      access)
   c. If no schema found → not a shadow candidate → fall through

3. Check if the tag matches a declared dimension in the schema

4. If all match:
   - `Shadowed` path: `((Shadowed) receiver).shadow().get(dimIdx, propIdx)`
   - Registry path: `evalContext.getShadowRegistry().get(receiver).get(dimIdx, propIdx)`

5. If any step fails → fall through to the existing pipeline that calls
   `visit(ctx.expression())` and processes the tag via the standard hash tag
   resolution (static methods, fuzzy, etc.)

**Key structural point:** this is a split in `visitHashTagExpression()` —
shadow detection before `visit(expression)`, existing pipeline after. The
existing code remains as the fallback.

**Interpreter registry access:** Via `evalContext.getShadowRegistry()` (the
`EvalContext` field, wired from `InterpretedEvaluator` → `EvalContext` →
visitor). For the `Shadowed` path, the registry is not needed —
`pojo.shadow()` is called directly. The `@Imperfect` auto-discovery path
(step 2b) also does not require a registry — it uses reflection directly.

**Index caching:** The string→index lookups (`"cf"` → 0, `"name"` → 0) are
resolved once per class and cached. Subsequent evaluations use the cached
integer indices directly.

## User-Facing API

### Annotated POJO (implements Shadowed)

```java
@Imperfect(certainty = true)
public class Diagnosis implements Shadowed {
    private String name;
    private int severity;
    private final Shadow shadow;

    public Diagnosis(String name, int severity) {
        this.name = name;
        this.severity = severity;
        this.shadow = new Shadow(ShadowSchema.fromClass(Diagnosis.class));
    }

    @Override
    public Shadow shadow() { return shadow; }

    // getters/setters...
}

// Set shadow values via Java API
diagnosis.shadow().set(
    diagnosis.shadow().schema().dimensionIndex("cf"),
    diagnosis.shadow().schema().propertyIndex("name"),
    new CertaintyFactor(0.7)
);

// Query from MVEL — no registry needed for Shadowed POJOs with @Imperfect
CertaintyFactor cf = (CertaintyFactor) MVEL.pojo(Diagnosis.class)
    .imports("org.mvel3.imperfect.CertaintyFactor")
    .compile("name#cf")
    .eval(diagnosis);
// cf.cf() == 0.7
```

The transpiler auto-discovers the `@Imperfect` annotation on `Diagnosis` at
transpile time and calls `ShadowSchema.fromClass(Diagnosis.class)` to resolve
indices. At runtime, since `Diagnosis implements Shadowed`, the generated code
calls `diagnosis.shadow().get(0, 0)` — no `ShadowRegistry` is needed.

### Third-Party POJO (registry path)

```java
// POJO you can't modify
public class ExternalDiagnosis {
    private String name;
    // getters...
}

// Register schema and attach shadow
ShadowSchema schema = ShadowSchema.builder(ExternalDiagnosis.class)
    .property("name")
    .dimension("cf", CertaintyFactor.class)
    .build();

ShadowRegistry registry = new ShadowRegistry();
registry.register(schema);

Shadow shadow = new Shadow(schema);
shadow.set(0, 0, new CertaintyFactor(0.7)); // cf=0, name=0
registry.attach(externalDiagnosis, shadow);

// Query from MVEL
CertaintyFactor cf = (CertaintyFactor) MVEL.pojo(ExternalDiagnosis.class)
    .shadowRegistry(registry)
    .imports("org.mvel3.imperfect.CertaintyFactor")
    .compile("name#cf")
    .eval(externalDiagnosis);
```

## Testing Strategy

### TCK Tests (MVELCompilerTest / ImperfectReasoningTest)

Theme: medical diagnosis system with uncertain findings.

**Happy path:**

1. **Shadow read — Shadowed interface path:**
   `diagnosis.name#cf` returns `CertaintyFactor(0.7)` — both modes
2. **Shadow read — registry path:**
   same expression on an unmodifiable POJO via registry — both modes
3. **Shadow in boolean expression:**
   `diagnosis.name#cf > 0.5#certainty` returns `true` — both modes
4. **Shadow with logical operators:**
   `diagnosis.name#cf && diagnosis.severity#cf` returns `CertaintyFactor.and(a, b)` — both modes
5. **Non-shadowed POJO falls through:**
   `temperature#fahrenheit` on a non-shadowed Quantity still works (existing pipeline)
6. **Unknown dimension tag falls through:**
   `diagnosis.name#fahrenheit` falls through to existing `#` pipeline

**Negative / edge-case:**

7. **Registry path — no shadow attached:**
   `diagnosis.name#cf` on a POJO where `registry.attach()` was never called →
   `ShadowNotAttachedException` with message naming the class — both modes
8. **Shadow attached, property never set:**
   Schema registered, shadow attached, but `shadow.set()` never called for the
   property → expression returns `null` with no error (this is correct: "not yet
   assessed" is a valid state; `null` distinguishes from any imperfect value)
9. **Multiple POJO types in one expression:**
   `diagnosis.name#cf > finding.name#cf` where both POJOs have shadows —
   two distinct registry lookups, each resolving correctly
10. **Unknown property in shadow access:**
    `diagnosis.unknownProp#cf` where `unknownProp` is not in the schema →
    fails at transpile time (transpiler knows the schema; throws
    `MVELCompilationException` naming the unknown property)
11. **Bare NameExpr — POJO context:**
    `name#cf` (bare property name in a POJO context evaluator) → resolves
    correctly via the implicit context POJO, same result as `diagnosis.name#cf`
12. **Registry path — subclass instance:**
    Schema registered for `Diagnosis.class`; registry path evaluated with an
    instance whose runtime class is `ExtendedDiagnosis extends Diagnosis` →
    `ShadowNotAttachedException` (registry uses identity map, not class
    inheritance; schema lookup succeeds for `Diagnosis`, but no shadow
    attached for the `ExtendedDiagnosis` instance)
13. **Auto-discovery — no registry, Shadowed POJO:**
    `@Imperfect(certainty = true)` on a `Shadowed` POJO, no `.shadowRegistry()`
    call → transpiler auto-discovers schema via `ShadowSchema.fromClass()`,
    generated code uses `pojo.shadow()` — works without any registry — both modes

### Unit Tests

1. **ShadowSchema.fromClass()** — record vs non-record ordering; inherited
   properties; getters vs fields; static field exclusion; non-prefixed
   accessor methods (e.g., `name()` without `get` prefix)
2. **ShadowSchema.builder()** — any-order property declaration, auto-sorts;
   misspelled property name throws at build time
3. **Shadow get/set** — dimension × property indexing
4. **ShadowRegistry** — schema cache + identity map attach/get;
   `ShadowNotAttachedException` on unattached POJO
5. **@ShadowDimension** — missing annotation throws at registration;
   duplicate tag across `certainty`/`dimensions` throws
6. **ShadowSchema.propertyIndex()** — unknown name throws `IllegalArgumentException`
   with valid properties listed; **dimensionIndex()** — unknown tag throws with
   valid tags listed

## Package Structure

```
org.mvel3.shadow/
├── Shadow.java
├── ShadowSchema.java
├── ShadowRegistry.java
├── ShadowNotAttachedException.java
├── Shadowed.java
├── Imperfect.java           (@Imperfect annotation)
└── ShadowDimension.java     (@ShadowDimension annotation — replaces SHADOW_TAG convention)
```

## Future Work

- **APT generation:** annotation processor generates `Shadowed` implementation
  and `ShadowSchema` constants for annotated POJOs
- **`.mvel` class files:** MVEL compiler generates shadow support for `.mvel`
  class definitions
- **Shadow write syntax:** `diagnosis.name#cf = 0.7#certainty` from MVEL
- **Shadow-aware modify():** Drools `modify($d) { name#cf = ... }` triggers
  agenda re-evaluation
- **Thread-safe registry:** `ConcurrentHashMap` with identity semantics +
  weak references for Drools multi-threaded evaluation
- **Junction tree sync:** shadow marginals update crisp values via
  `toCrisp()` contract (D12)
- **Null disambiguation:** shadow distinguishes "never set" / "explicitly null" /
  "unknown" / "unknowable" per property
- **`double[]` optimization:** scalar imperfect types use `double[]` per
  dimension instead of `Object[]` to avoid boxing

## References

- D11, D12, D13 from `specs/issue-611-imperfect-reasoning/decisions.md`
- `MVELToJavaRewriter.java` lines 238-360 (HashTagExpr dispatch pipeline)
- `CompilerParameters.java` (compilation parameter wiring — Java record, 17 components)
- `TranspilerContext.java` (type resolution during transpilation)
- `MVELTranspiler.java` lines 157-172 (OperatorRegistry constructor injection pattern)
- `MVELCompiler.java` lines 388-396 (OperatorRegistry evaluator instantiation pattern)
- `InterpretedEvaluator.java` lines 29-32 (withFuzzySetProvider pattern for interpreter wiring)
- `ReflectivePropertyResolver.java` (MVEL property resolution — defines canonical property set)
- `Probability.java`, `CertaintyFactor.java` (existing imperfect value types)
- `ImperfectReasoningTest.java` (existing TCK tests)
- Decision review: `/Users/mdproctor/reviews/mvel/issue-658-decision-20261214-141131/`
