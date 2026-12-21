# Runtime Schema Version Validation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-669-runtime-schema-validation/2026-12-21-runtime-schema-validation-design.md`
**Focal issue:** #669 — Runtime schema version validation for transpiled shadow access
**Issue group:** #669

**Goal:** Detect stale compiled MVEL expressions at evaluator instantiation
by comparing baked schema fingerprints against the live schema.

**Architecture:** `ShadowSchema` gains a `fingerprint()` method producing
a canonical string of property names and dimension tags.
`TranspilerContext` collects fingerprints during transpilation.
`MVELTranspiler` bakes them as a `static final Map` in the generated
evaluator class and emits a validation call in the constructor.
`SchemaVersionMismatchException` is thrown on mismatch.

**Tech Stack:** Java 17, JavaParser AST generation, JUnit 5 + AssertJ

## Global Constraints

- JDK 17+ required
- Property names and dimension tags are already in canonical order
  (TreeMap) — no additional sorting needed
- Fingerprint validation runs once per evaluator instantiation — zero
  hot-path cost
- Interpreter path is unaffected (always uses live schema)

---

## Batch 1: Foundation — ShadowSchema fingerprint and validation

### Task 1: ShadowSchema.fingerprint() and SchemaVersionMismatchException

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/shadow/ShadowSchema.java`
- Create: `mvel3-core/src/main/java/org/mvel3/shadow/SchemaVersionMismatchException.java`
- Test: `mvel3-imperfect/src/test/java/org/mvel3/shadow/ShadowSchemaTest.java`

**Interfaces:**
- Produces: `ShadowSchema.fingerprint()` → `String` (canonical format: `"prop1,prop2|dim1,dim2"`)
- Produces: `ShadowSchema.validateFingerprints(Map<String, String>, ShadowRegistry)` → void or throws
- Produces: `SchemaVersionMismatchException` extends `RuntimeException`

- [ ] **Step 1: Write failing tests for fingerprint()**

Add to `ShadowSchemaTest`:

```java
@Test
void fingerprint_producesCanonicalString() {
    ShadowSchema schema = ShadowSchema.fromClass(PatientRecord.class);
    // PatientRecord has properties: age, name (alphabetical)
    // Dimensions: cf, prob (alphabetical from TreeMap)
    assertThat(schema.fingerprint()).isEqualTo("age,name|cf,prob");
}

@Test
void fingerprint_singleDimension() {
    ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
    // MedicalDiagnosis record: name, severity (declaration order)
    // Dimension: cf
    assertThat(schema.fingerprint()).isEqualTo("name,severity|cf");
}

@Test
void fingerprint_stableAcrossCalls() {
    ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
    String first = schema.fingerprint();
    String second = schema.fingerprint();
    assertThat(first).isEqualTo(second);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-imperfect -Dtest=ShadowSchemaTest#fingerprint_producesCanonicalString+fingerprint_singleDimension+fingerprint_stableAcrossCalls`
Expected: FAIL — `fingerprint()` method does not exist

- [ ] **Step 3: Create SchemaVersionMismatchException**

Create `mvel3-core/src/main/java/org/mvel3/shadow/SchemaVersionMismatchException.java`:

```java
package org.mvel3.shadow;

public class SchemaVersionMismatchException extends RuntimeException {
    public SchemaVersionMismatchException(String message) {
        super(message);
    }
}
```

- [ ] **Step 4: Implement fingerprint() on ShadowSchema**

Add to `ShadowSchema.java`:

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

- [ ] **Step 5: Run fingerprint tests to verify they pass**

Run: `mvn test -pl mvel3-imperfect -Dtest=ShadowSchemaTest#fingerprint_producesCanonicalString+fingerprint_singleDimension+fingerprint_stableAcrossCalls`
Expected: PASS

- [ ] **Step 6: Write failing tests for validateFingerprints()**

Add to `ShadowSchemaTest`:

```java
@Test
void validateFingerprints_matchingSchema_noException() {
    ShadowSchema schema = ShadowSchema.fromClass(MedicalDiagnosis.class);
    Map<String, String> expected = Map.of(
            MedicalDiagnosis.class.getName(), schema.fingerprint());
    // Should not throw
    ShadowSchema.validateFingerprints(expected, null);
}

@Test
void validateFingerprints_mismatchedSchema_throwsWithDiagnostic() {
    String wrongFingerprint = "name,severity,notes|cf";
    Map<String, String> expected = Map.of(
            MedicalDiagnosis.class.getName(), wrongFingerprint);
    assertThatThrownBy(() -> ShadowSchema.validateFingerprints(expected, null))
            .isInstanceOf(SchemaVersionMismatchException.class)
            .hasMessageContaining("compiled with [name,severity,notes|cf]")
            .hasMessageContaining("current schema is [name,severity|cf]");
}

@Test
void validateFingerprints_classNotFound_throwsWithMessage() {
    Map<String, String> expected = Map.of(
            "com.nonexistent.Gone", "a,b|cf");
    assertThatThrownBy(() -> ShadowSchema.validateFingerprints(expected, null))
            .isInstanceOf(SchemaVersionMismatchException.class)
            .hasMessageContaining("class not found")
            .hasMessageContaining("com.nonexistent.Gone");
}

@Test
void validateFingerprints_withRegistry_usesRegistrySchema() {
    ShadowRegistry registry = new ShadowRegistry();
    ShadowSchema schema = ShadowSchema.builder(ExternalDiagnosis.class)
            .property("name")
            .dimension("cf", CertaintyFactor.class)
            .build();
    registry.register(schema);

    Map<String, String> expected = Map.of(
            ExternalDiagnosis.class.getName(), schema.fingerprint());
    // Should not throw — registry provides the schema
    ShadowSchema.validateFingerprints(expected, registry);
}
```

Note: `ExternalDiagnosis` is defined in `ShadowCompanionTest` — if not
accessible from `ShadowSchemaTest`, define a local unannotated POJO:

```java
public static class UnannotatedPojo {
    private String name;
    public String getName() { return name; }
}
```

- [ ] **Step 7: Run validation tests to verify they fail**

Run: `mvn test -pl mvel3-imperfect -Dtest=ShadowSchemaTest#validateFingerprints_matchingSchema_noException+validateFingerprints_mismatchedSchema_throwsWithDiagnostic+validateFingerprints_classNotFound_throwsWithMessage+validateFingerprints_withRegistry_usesRegistrySchema`
Expected: FAIL — `validateFingerprints()` does not exist

- [ ] **Step 8: Implement validateFingerprints() on ShadowSchema**

Add to `ShadowSchema.java`:

```java
public static void validateFingerprints(java.util.Map<String, String> expected, ShadowRegistry registry) {
    for (java.util.Map.Entry<String, String> entry : expected.entrySet()) {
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
        ShadowSchema liveSchema = (registry != null) ? registry.schemaFor(clazz) : null;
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

- [ ] **Step 9: Run all validation tests to verify they pass**

Run: `mvn test -pl mvel3-imperfect -Dtest=ShadowSchemaTest`
Expected: PASS (all existing + new tests)

- [ ] **Step 10: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/shadow/SchemaVersionMismatchException.java \
       mvel3-core/src/main/java/org/mvel3/shadow/ShadowSchema.java \
       mvel3-imperfect/src/test/java/org/mvel3/shadow/ShadowSchemaTest.java
git commit -m "feat: add ShadowSchema.fingerprint() and validateFingerprints()

Canonical string fingerprint for schema version validation.
One-time check at evaluator instantiation catches stale compiled
expressions against changed POJOs.

Refs #669"
```

## Batch 2: Transpiler wiring — bake and validate fingerprints

### Task 2: TranspilerContext fingerprint collection

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java`

**Interfaces:**
- Consumes: `ShadowSchema.fingerprint()` → `String` (from Task 1)
- Produces: `TranspilerContext.recordShadowFingerprint(String className, String fingerprint)` → void
- Produces: `TranspilerContext.getShadowFingerprints()` → `Map<String, String>`
- Produces: `TranspilerContext.hasShadowFingerprints()` → `boolean`

- [ ] **Step 1: Add fingerprint map to TranspilerContext**

Add field and methods to `TranspilerContext.java`:

```java
private final Map<String, String> shadowFingerprints = new java.util.LinkedHashMap<>();

public void recordShadowFingerprint(String className, String fingerprint) {
    shadowFingerprints.put(className, fingerprint);
}

public Map<String, String> getShadowFingerprints() {
    return shadowFingerprints;
}

public boolean hasShadowFingerprints() {
    return !shadowFingerprints.isEmpty();
}
```

- [ ] **Step 2: Record fingerprints in tryShadowAccess**

In `MVELToJavaRewriter.tryShadowAccess()`, after the schema is resolved
and validated (after line 1063 `propIdx = schema.propertyIndex(propertyName)`),
add:

```java
context.recordShadowFingerprint(receiverClass.getCanonicalName(), schema.fingerprint());
```

- [ ] **Step 3: Record fingerprints in processShadowAssign**

In `MVELToJavaRewriter.processShadowAssign()`, after the schema is resolved
and validated (after line 2180 `propIdx = schema.propertyIndex(propertyName)`),
add the same call:

```java
context.recordShadowFingerprint(receiverClass.getCanonicalName(), schema.fingerprint());
```

- [ ] **Step 4: Compile to verify no regressions**

Run: `mvn compile -pl mvel3-core`
Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java \
       mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java
git commit -m "feat: collect shadow fingerprints during transpilation

TranspilerContext records each POJO class + fingerprint pair when
tryShadowAccess or processShadowAssign resolves a ShadowSchema.

Refs #669"
```

### Task 3: MVELTranspiler constructor generation with fingerprint validation

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELTranspiler.java`
- Test: `mvel3-imperfect/src/test/java/org/mvel3/tck/ShadowCompanionTest.java`

**Interfaces:**
- Consumes: `TranspilerContext.hasShadowFingerprints()` → `boolean` (from Task 2)
- Consumes: `TranspilerContext.getShadowFingerprints()` → `Map<String, String>` (from Task 2)
- Consumes: `ShadowSchema.validateFingerprints(Map, ShadowRegistry)` (from Task 1)

- [ ] **Step 1: Write failing TCK test — happy path**

Add to `ShadowCompanionTest`:

```java
@Test
void schemaValidation_matchingSchema_evaluatesSuccessfully() {
    Diagnosis d = new Diagnosis("flu", 3);
    ShadowSchema schema = d.shadow().schema();
    d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
            CertaintyFactor.certainty("0.8"));

    Object result = MVEL.pojo(Diagnosis.class)
            .expression("name#cf")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

    assertThat(result).isEqualTo(CertaintyFactor.certainty("0.8"));
}
```

This test already passes with existing code — it verifies the happy path
still works after adding fingerprint validation. Run it first to establish
the baseline.

- [ ] **Step 2: Run test to verify it passes (baseline)**

Run: `mvn test -pl mvel3-imperfect -Dtest=ShadowCompanionTest#schemaValidation_matchingSchema_evaluatesSuccessfully`
Expected: PASS (existing behavior)

- [ ] **Step 3: Write failing test — schema mismatch via direct validateFingerprints**

The TCK can't change a class between compile and eval in the same JVM.
Instead, test the validation mechanism directly by calling
`validateFingerprints` with a wrong fingerprint matching the generated
code's behavior:

```java
@Test
void schemaValidation_mismatchedFingerprint_throwsAtInstantiation() {
    // Simulate a stale compiled expression: the baked fingerprint
    // has a property that no longer exists on the live schema
    Map<String, String> staleFingerprints = java.util.Map.of(
            Diagnosis.class.getName(), "name,notes,severity|cf");

    assertThatThrownBy(() ->
            ShadowSchema.validateFingerprints(staleFingerprints, null))
            .isInstanceOf(org.mvel3.shadow.SchemaVersionMismatchException.class)
            .hasMessageContaining("compiled with [name,notes,severity|cf]")
            .hasMessageContaining("current schema is [name,severity|cf]");
}
```

- [ ] **Step 4: Run test to verify it passes (uses Task 1 implementation)**

Run: `mvn test -pl mvel3-imperfect -Dtest=ShadowCompanionTest#schemaValidation_mismatchedFingerprint_throwsAtInstantiation`
Expected: PASS (validateFingerprints already implemented in Task 1)

- [ ] **Step 5: Modify MVELTranspiler to bake fingerprint map and emit validation**

In `MVELTranspiler.transpile()`, after the existing constructor generation
block (after line 201), add fingerprint baking. The changes:

1. Expand the constructor-generation condition to include
   `context.hasShadowFingerprints()`:

```java
boolean hasShadowFingerprints = context.hasShadowFingerprints();

if (hasOperators || hasShadows || hasMetaModel || hasShadowFingerprints) {
```

2. After the existing constructor parameter assignments (after the
   `hasMetaModel` block), add the fingerprint static field and
   validation call:

```java
if (hasShadowFingerprints) {
    unit.addImport(org.mvel3.shadow.ShadowSchema.class.getCanonicalName());

    // Build Map.of() arguments: alternating key, value string literals
    Map<String, String> fps = context.getShadowFingerprints();
    StringBuilder mapInit = new StringBuilder("java.util.Map.of(");
    int i = 0;
    for (Map.Entry<String, String> e : fps.entrySet()) {
        if (i > 0) mapInit.append(", ");
        mapInit.append("\"").append(e.getKey()).append("\", \"").append(e.getValue()).append("\"");
        i++;
    }
    mapInit.append(")");

    classDeclaration.addFieldWithInitializer(
            "java.util.Map<String, String>",
            "__shadowFingerprints",
            com.github.javaparser.StaticJavaParser.parseExpression(mapInit.toString()),
            com.github.javaparser.ast.Modifier.Keyword.PRIVATE,
            com.github.javaparser.ast.Modifier.Keyword.STATIC,
            com.github.javaparser.ast.Modifier.Keyword.FINAL);

    // Add validation call in constructor body
    // ShadowSchema.validateFingerprints(__shadowFingerprints, __shadowRegistry)
    // __shadowRegistry may not exist (Shadowed-only path), so use null
    com.github.javaparser.ast.expr.Expression registryArg = hasShadows
            ? new com.github.javaparser.ast.expr.NameExpr("__shadowRegistry")
            : new com.github.javaparser.ast.expr.NullLiteralExpr();

    ctor.getBody().addStatement(new com.github.javaparser.ast.stmt.ExpressionStmt(
            new com.github.javaparser.ast.expr.MethodCallExpr(
                    new com.github.javaparser.ast.expr.NameExpr("ShadowSchema"),
                    "validateFingerprints",
                    com.github.javaparser.ast.NodeList.nodeList(
                            new com.github.javaparser.ast.expr.NameExpr("__shadowFingerprints"),
                            registryArg))));
}
```

- [ ] **Step 6: Run all shadow tests to verify no regressions**

Run: `mvn test -pl mvel3-imperfect -Dtest=ShadowCompanionTest+ShadowSchemaTest+ShadowRegistryTest`
Expected: PASS

- [ ] **Step 7: Verify generated code contains fingerprint validation**

Add a transpiler-level test to verify the generated Java source includes
the fingerprint map. Add to `ShadowCompanionTest` or create in
`MVELTranspilerTest`:

```java
@Test
void transpiler_shadowAccess_bakesFingerprint() {
    // Use MVELTranspiler directly to inspect generated code
    String expression = "name#cf";
    // Transpile with Diagnosis as context POJO
    // Verify the generated source contains __shadowFingerprints
    // and the validateFingerprints call
    var result = MVEL.pojo(Diagnosis.class)
            .expression(expression)
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .transpile();
    String generatedSource = result.getUnit().toString();
    assertThat(generatedSource).contains("__shadowFingerprints");
    assertThat(generatedSource).contains("validateFingerprints");
    assertThat(generatedSource).contains("name,severity|cf");
}
```

- [ ] **Step 8: Run transpiler test**

Run: `mvn test -pl mvel3-imperfect -Dtest=ShadowCompanionTest#transpiler_shadowAccess_bakesFingerprint`
Expected: PASS

- [ ] **Step 9: Run full test suite to verify no regressions**

Run: `mvn test`
Expected: BUILD SUCCESS

- [ ] **Step 10: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELTranspiler.java \
       mvel3-imperfect/src/test/java/org/mvel3/tck/ShadowCompanionTest.java
git commit -m "feat: bake shadow fingerprints in generated evaluator constructors

MVELTranspiler emits a static __shadowFingerprints map and a
validateFingerprints() call in every evaluator constructor that
uses shadow access. Mismatch throws SchemaVersionMismatchException
at instantiation with a diagnostic showing expected vs live schema.

Refs #669"
```

## References

- `docs/specs/issue-669-runtime-schema-validation/2026-12-21-runtime-schema-validation-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/shadow/ShadowSchema.java` — fingerprint() and validateFingerprints() target
- `mvel3-core/src/main/java/org/mvel3/transpiler/context/TranspilerContext.java` — fingerprint collection
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:1062-1063` — where indices are baked
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELTranspiler.java:161-201` — constructor generation
- `mvel3-imperfect/src/test/java/org/mvel3/shadow/ShadowSchemaTest.java` — unit tests
- `mvel3-imperfect/src/test/java/org/mvel3/tck/ShadowCompanionTest.java` — TCK tests
- GitHub #669, #658, #663
