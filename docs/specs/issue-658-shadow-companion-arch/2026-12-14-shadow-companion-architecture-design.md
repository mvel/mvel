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

    public int propertyCount() { return propertyNames.length; }
    public int dimensionCount() { return dimensionTags.length; }
    public int propertyIndex(String name) { return propertyIndex.get(name); }
    public int dimensionIndex(String tag) { return dimensionIndex.get(tag); }
    public boolean hasDimension(String tag) { return dimensionIndex.containsKey(tag); }

    public static ShadowSchema fromClass(Class<?> clazz) { ... }
    public static Builder builder(Class<?> clazz) { return new Builder(clazz); }
}
```

**Index assignment algorithm:**
- **Records:** `Class.getRecordComponents()` declaration order (JVM-specified)
- **Non-record POJOs:** alphabetical by property name (deterministic, cross-JVM stable)
- **Builder:** must assign indices in the same order as the reflective path. Validates
  against canonical ordering at build time; throws if divergent.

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

    public Shadow get(Object pojo) {
        return shadows.get(pojo);
    }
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
generates `ShadowRegistry.get(pojo).get(dim, prop)`.

The interpreter performs the same check at runtime, cached per class after
first access.

### @Imperfect Annotation

```java
package org.mvel3.shadow;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Imperfect {
    boolean certainty() default false;   // tag: "cf", type: CertaintyFactor
    boolean probability() default false; // tag: "prob", type: Probability
    Class<?>[] dimensions() default {};  // custom types — must have SHADOW_TAG
}
```

**Built-in dimension mapping:**

| Attribute | Tag | Type |
|-----------|-----|------|
| `certainty` | `cf` | `CertaintyFactor` |
| `probability` | `prob` | `Probability` |

**Custom dimension convention:** Types passed via `dimensions()` must declare
`public static final String SHADOW_TAG = "myTag"`. The schema builder reads
this field; throws if missing.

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

Properties must be declared in canonical order (alphabetical for non-records,
declaration order for records). The builder validates this at `build()` time.

### Reflective Registration

For annotated POJOs:

```java
ShadowSchema schema = ShadowSchema.fromClass(Diagnosis.class);
registry.register(schema);
```

Reads `@Imperfect` annotation, enumerates bean properties in canonical order,
builds the schema. One-off reflection cost, cached thereafter.

## Transpiler Wiring

### HashTag Dispatch — Priority 0: Shadow Access

Added as the first check in the `HashTagExpr` case of
`MVELToJavaRewriter.rewriteNode()`, before the existing currency/static
method/fuzzy/fallback pipeline.

**Detection logic:**
1. Check if inner expression is a `FieldAccessExpr` (or getter `MethodCallExpr`)
2. Extract the receiver expression (e.g., `diagnosis` from `diagnosis.name`)
3. Resolve the receiver's type (e.g., `Diagnosis`)
4. Look up `ShadowSchema` for that type in `TranspilerContext.getShadowRegistry()`
5. Check if the tag matches a declared dimension name
6. If all match → generate shadow access code
7. If any fail → fall through to existing pipeline

**Generated code (Shadowed path):**
```java
// diagnosis.name#cf →
((CertaintyFactor) diagnosis.shadow().get(0, 0))
```

**Generated code (registry path):**
```java
// diagnosis.name#cf →
((CertaintyFactor) ShadowRegistry.get(diagnosis).get(0, 0))
```

The dimension index and property index are resolved to `int` constants at
transpile time. The cast to the dimension type provides compile-time safety.

### CompilerParameters Integration

`CompilerParameters` gains a `shadowRegistry()` field:

```java
public class CompilerParameters {
    ...
    private ShadowRegistry shadowRegistry;

    public CompilerParameters shadowRegistry(ShadowRegistry registry) {
        this.shadowRegistry = registry;
        return this;
    }
}
```

Threaded to `TranspilerContext` during compilation setup. The transpiler uses
it for schema lookups at transpile time.

### MVELBuilder Integration

```java
Object result = MVEL.pojo(Diagnosis.class)
    .shadowRegistry(registry)
    .imports("org.mvel3.imperfect.CertaintyFactor")
    .compile("name#cf")
    .eval(diagnosis);
```

## Interpreter Wiring

The interpreter handles `HashTagExpr` nodes with shadow access using the
same detection logic as the transpiler, but resolved at runtime:

1. Extract the receiver object and property name from the inner expression AST
   (do NOT fully evaluate the inner expression — `diagnosis.name` would yield
   a `String`, losing the receiver). Evaluate only the receiver (`diagnosis`)
2. Check if the receiver's class has a `ShadowSchema` (cached per-class lookup)
3. If yes, resolve dimension index from tag name, property index from property name
4. Access the shadow: `Shadowed` interface path or registry path
5. Return the value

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

// Query from MVEL
CertaintyFactor cf = (CertaintyFactor) MVEL.pojo(Diagnosis.class)
    .imports("org.mvel3.imperfect.CertaintyFactor")
    .compile("name#cf")
    .eval(diagnosis);
// cf.cf() == 0.7
```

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

### Unit Tests

1. **ShadowSchema.fromClass()** — record vs non-record ordering
2. **ShadowSchema.builder()** — validates canonical ordering
3. **Shadow get/set** — dimension × property indexing
4. **ShadowRegistry** — schema cache + identity map attach/get

## Package Structure

```
org.mvel3.shadow/
├── Shadow.java
├── ShadowSchema.java
├── ShadowRegistry.java
├── Shadowed.java
└── Imperfect.java          (@Imperfect annotation)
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
- `MVELToJavaRewriter.java` lines 243-350 (HashTagExpr dispatch pipeline)
- `CompilerParameters.java` (compilation parameter wiring)
- `TranspilerContext.java` (type resolution during transpilation)
- `Probability.java`, `CertaintyFactor.java` (existing imperfect value types)
- `PojoEvaluatorTemplate.java` (POJO evaluator template)
- `ImperfectReasoningTest.java` (existing TCK tests)
- Decision review: `/Users/mdproctor/reviews/mvel/issue-658-decision-20261214-141131/`
