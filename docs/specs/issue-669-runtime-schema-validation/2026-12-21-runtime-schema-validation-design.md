# Runtime Schema Version Validation — Design Spec

**Issue:** #669
**Parent:** #663 (Shadow Companion Follow-ups) → #611 (Imperfect Reasoning)
**Depends on:** #658 (Shadow Companion Architecture)

## Overview

The transpiler bakes `ShadowSchema` dimension and property indices as integer
literals in generated evaluator code. If the POJO class changes after
compilation (property added, removed, or renamed), those baked indices silently
access the wrong slot — no error, just wrong values.

This feature adds a one-time canonical string fingerprint check at evaluator
instantiation. The fingerprint encodes the schema's property names and
dimension tags in canonical order. A mismatch between the compile-time
fingerprint and the live schema throws immediately with a diagnostic message.

## Design

### Fingerprint Format

The fingerprint is a canonical string: sorted property names joined by `,`,
then `|`, then sorted dimension tags joined by `,`.

```
age,name,severity|cf,prob
```

For schemas with no dimensions (not expected in practice but handled for
completeness): `age,name,severity|` (trailing pipe, no dimension segment).

`ShadowSchema` gains a `fingerprint()` method:

```java
public String fingerprint() {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < propertyNames.length; i++) {
        if (i > 0) sb.append(',');
        sb.append(propertyNames[i]);
    }
    sb.append('|');
    for (int i = 0; i < dimensionTags.length; i++) {
        if (i > 0) sb.append(',');
        sb.append(dimensionTags[i]);
    }
    return sb.toString();
}
```

Property names and dimension tags are already stored in canonical
(sorted/stable) order in `ShadowSchema` — `TreeMap` ordering for both
`discoverProperties` and `resolveDimensions`. No additional sorting needed.

### Compile-Time: Bake the Fingerprint

In `MVELTranspiler.transpile()`, after the constructor is generated for
shadow-enabled evaluators (line 177-188), the transpiler:

1. Collects all `ShadowSchema` instances used during transpilation (already
   resolved in `tryShadowAccess` and `processShadowAssign`)
2. Generates a `static final Map<String, String>` field mapping POJO class
   names to their compile-time fingerprints
3. Generates a validation call in the constructor body, after the
   `__shadowRegistry` assignment

Generated code shape:

```java
public class MvelEvaluator_123 implements Evaluator<Diagnosis, Void, Object> {

    private static final java.util.Map<String, String> __shadowFingerprints = java.util.Map.of(
        "com.example.Diagnosis", "age,name,severity|cf,prob"
    );

    private final ShadowRegistry __shadowRegistry;

    public MvelEvaluator_123(ShadowRegistry __shadowRegistry) {
        this.__shadowRegistry = __shadowRegistry;
        org.mvel3.shadow.ShadowSchema.validateFingerprints(__shadowFingerprints, __shadowRegistry);
    }

    // ...
}
```

### Fingerprint Collection During Transpilation

`TranspilerContext` gains a `Map<String, String> shadowFingerprints` field.
Each time `tryShadowAccess` or `processShadowAssign` resolves a
`ShadowSchema`, it records:

```java
context.recordShadowFingerprint(receiverClass.getCanonicalName(), schema.fingerprint());
```

This is idempotent — the same class always produces the same fingerprint
within a single transpilation. After transpilation, the map contains one
entry per POJO class that had shadow access in the expression.

### Validation Method

`ShadowSchema` gains a static validation method:

```java
public static void validateFingerprints(Map<String, String> expected, ShadowRegistry registry) {
    for (Map.Entry<String, String> entry : expected.entrySet()) {
        String className = entry.getKey();
        String expectedFingerprint = entry.getValue();
        Class<?> clazz;
        try {
            clazz = Class.forName(className);
        } catch (ClassNotFoundException e) {
            throw new SchemaVersionMismatchException(
                "Shadow schema class not found: " + className +
                " — the POJO class may have been removed or renamed since this expression was compiled");
        }
        ShadowSchema liveSchema = registry.schemaFor(clazz);
        if (liveSchema == null) {
            liveSchema = fromClass(clazz);
        }
        String liveFingerprint = liveSchema.fingerprint();
        if (!expectedFingerprint.equals(liveFingerprint)) {
            throw new SchemaVersionMismatchException(
                "Shadow schema mismatch for " + className +
                ": compiled with [" + expectedFingerprint +
                "] but current schema is [" + liveFingerprint +
                "]. Recompile the MVEL expression against the updated POJO.");
        }
    }
}
```

### Shadowed Interface Path

For POJOs that implement `Shadowed` directly (no registry), the transpiler
still bakes the fingerprint. The validation method needs a variant that
validates without a registry — it calls `ShadowSchema.fromClass()` directly:

```java
public static void validateFingerprints(Map<String, String> expected) {
    for (Map.Entry<String, String> entry : expected.entrySet()) {
        // same as above but only uses fromClass(), no registry lookup
    }
}
```

The transpiler emits the registry variant when `hasShadows` is true, and
the no-registry variant when shadow access is via `Shadowed` only.

Actually, the validation can be unified: `validateFingerprints` tries the
registry first (if non-null), falls back to `fromClass()`. A single method
with a `@Nullable ShadowRegistry` parameter:

```java
public static void validateFingerprints(Map<String, String> expected, ShadowRegistry registry) {
    // registry may be null for Shadowed-only path
    for (Map.Entry<String, String> entry : expected.entrySet()) {
        String className = entry.getKey();
        String expectedFingerprint = entry.getValue();
        Class<?> clazz;
        try {
            clazz = Class.forName(className);
        } catch (ClassNotFoundException e) {
            throw new SchemaVersionMismatchException(/* ... */);
        }
        ShadowSchema liveSchema = (registry != null) ? registry.schemaFor(clazz) : null;
        if (liveSchema == null) {
            liveSchema = fromClass(clazz);
        }
        String liveFingerprint = liveSchema.fingerprint();
        if (!expectedFingerprint.equals(liveFingerprint)) {
            throw new SchemaVersionMismatchException(/* ... */);
        }
    }
}
```

For the `Shadowed` path (no registry), the transpiler must still generate a
constructor — currently `hasShadows` (line 158) is false when there's no
registry, so no constructor is generated. The condition for constructor
generation expands from `hasOperators || hasShadows || hasMetaModel` to also
include `hasShadowFingerprints` (true when `tryShadowAccess` recorded any
fingerprints during transpilation). The transpiler adds a no-arg constructor
with the validation call:

```java
public MvelEvaluator_123() {
    org.mvel3.shadow.ShadowSchema.validateFingerprints(__shadowFingerprints, null);
}
```

This constructor coexists cleanly with `MVELCompiler.createEvaluatorInstance`
(line 468-476), which already calls the no-arg constructor via
`evaluatorDefinition.getConstructor().newInstance()`.

### SchemaVersionMismatchException

New exception in `org.mvel3.shadow`:

```java
public class SchemaVersionMismatchException extends RuntimeException {
    public SchemaVersionMismatchException(String message) {
        super(message);
    }
}
```

Unchecked — this is a deployment error, not a recoverable condition.

### Interpreter Path

The interpreter resolves schemas at evaluation time (every call to
`tryShadowAccessInterpreted`), so it always uses the live schema. No
fingerprint validation needed — the indices are never baked.

## Scope

**In scope:**
- `ShadowSchema.fingerprint()` method
- `ShadowSchema.validateFingerprints()` static method
- `SchemaVersionMismatchException`
- `TranspilerContext.recordShadowFingerprint()` for compile-time collection
- `MVELTranspiler` constructor generation: bake fingerprint map, emit validation call
- TCK tests for validation

**Out of scope:**
- Per-access validation (rejected — pipeline handles POJO changes)
- Fingerprint for interpreted mode (unnecessary — live schema always used)
- Schema versioning for `double[]` optimization (Item 4 of #663 — same
  fingerprint mechanism applies when it lands)

## Testing Strategy

### TCK Tests (MVELCompilerTest or ShadowCompanionTest)

Theme: medical diagnosis system — schema evolution during system upgrade.

1. **Happy path** — compile `diagnosis.name#cf`, evaluate against unchanged
   POJO — works, no exception
2. **Property added** — compile against `Diagnosis(name, severity)`, evaluate
   against `Diagnosis(name, severity, notes)` — throws
   `SchemaVersionMismatchException` with message showing both fingerprints
3. **Property removed** — compile against 3-property POJO, evaluate against
   2-property POJO — throws with diagnostic
4. **Dimension changed** — compile against `@Imperfect(dimensions = {CF, Prob})`,
   evaluate against `@Imperfect(dimensions = {CF})` — throws
5. **Same schema, different class** — compile against `DiagnosisV1`, evaluate
   against `DiagnosisV2` with identical properties and dimensions — passes
   (fingerprint is content-based, not identity-based)
6. **Registry path** — same validation works for ShadowRegistry-based access
7. **Shadowed path** — same validation works for `implements Shadowed` access

### Unit Tests (ShadowSchemaTest)

8. **fingerprint() format** — verify canonical string format for known schema
9. **fingerprint() stability** — same class produces same fingerprint across
   calls
10. **validateFingerprints() match** — no exception when fingerprints match
11. **validateFingerprints() mismatch** — throws with expected message
12. **validateFingerprints() class not found** — throws with class-not-found
    message

## Implementation Notes

**Fingerprint map generation:** Use `java.util.Map.of()` for the static field
(up to 10 entries, which covers any realistic expression). Expressions
accessing shadows on more than 10 distinct POJO classes would need
`Map.ofEntries()` — vanishingly unlikely in practice.

**Constructor ordering:** The validation call must come after the
`__shadowRegistry` assignment so the registry is available for schema lookup.

**Cost:** One `String.equals()` per POJO class per evaluator instantiation.
Zero hot-path overhead.

## References

- #658 spec — D-A constraint (index stability)
- #663 spec — ShadowSchema CACHE (D-A) section
- `ShadowSchema.java` — `propertyNames`, `dimensionTags` arrays
- `MVELToJavaRewriter.java:1062-1063` — where indices are baked
- `MVELTranspiler.java:177-188` — constructor generation for shadow registry
- `MVELCompiler.java:390-414` — evaluator instantiation with registry injection
- `decisions.md` — D1 (one-time validation), D2 (canonical string format)
