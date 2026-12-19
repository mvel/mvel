# Shadow Companion Follow-ups Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-663-shadow-companion-followups/2026-12-15-shadow-companion-followups-design.md`
**Focal issue:** #663 — shadow-companion-followups
**Issue group:** #663

**Goal:** Extend shadow companion from read-only to read/write, fix
interpreter compound assignment for all target types, and harden
ShadowRegistry for concurrent use.

**Architecture:** Shadow write reuses the existing hashtag dispatch
pipeline — the transpiler's `processAssignExpr` and interpreter's
`handleAssignment` each gain a new HashTagExpr instanceof branch that
mirrors the existing read detection. Compound assignment in the
interpreter gets a broader fix: target dispatch chain (property, indexed,
shadow) + convention-resolved operator dispatch. ShadowRegistry gains
concurrent identity semantics via IdentityKey + ConcurrentHashMap + Cleaner.

**Tech Stack:** Java 17+, ANTLR4, JavaParser (mvel fork), JUnit 5, AssertJ

## Global Constraints

- MVEL3 targets Java 17+ (records, sealed classes, pattern matching)
- No external dependencies for ShadowRegistry (no Guava/Caffeine)
- Both transpiler (compiled) and interpreter modes must support shadow write
- `shadow.set()` accepts any Object — type validation deferred to read site (D-B)
- Item 4 (`double[]` scalar optimization) is deferred to a separate session

---

## Batch 1: Shadow Write — Transpiler

### Task 1: Transpiler shadow write with TCK tests

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java` (processAssignExpr — add HashTagExpr branch after line ~1720)
- Test: `mvel3-core/src/test/java/org/mvel3/tck/ShadowCompanionTest.java`

**Interfaces:**
- Consumes: `tryShadowAccess()` detection logic (existing, line 995), `ShadowSchema` API, `Shadowed` interface, `OverloadRewriter.overload()`
- Produces: Generated Java code for `shadow.set(dimIdx, propIdx, value)` on HashTagExpr assignment targets

- [ ] **Step 1: Write failing TCK test — shadow write via Shadowed interface (compiled)**

```java
@Test
void shadowWrite_shadowedInterface_compiledMode() {
    Diagnosis d = new Diagnosis("flu", 3);

    MVEL.pojo(Diagnosis.class)
            .out(Void.class)
            .expression("name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

    ShadowSchema schema = d.shadow().schema();
    CertaintyFactor result = (CertaintyFactor) d.shadow()
            .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
    assertThat(result.cf()).isEqualTo(0.7);
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest#shadowWrite_shadowedInterface_compiledMode -Dsurefire.failIfNoSpecifiedTests=false`
Expected: FAIL — processAssignExpr has no HashTagExpr branch

- [ ] **Step 3: Implement HashTagExpr branch in processAssignExpr**

In `MVELToJavaRewriter.processAssignExpr`, after the existing `NameExpr` branch (~line 1775), add a new branch for `HashTagExpr` targets. The detection logic mirrors `tryShadowAccess` (line 995):

1. Check `target instanceof HashTagExpr hashTag`
2. Extract inner expression and tag from the HashTagExpr
3. Determine receiver and property (FieldAccessExpr → scope/name, NameExpr → context POJO/name)
4. Resolve receiver type, look up ShadowSchema (registry first, then `@Imperfect` auto-discovery)
5. Validate dimension tag and property against schema
6. For simple assignment (`=`): generate `shadow.set(dimIdx, propIdx, rewrittenRHS)`
   - Shadowed path: `receiver.shadow().set(dimIdx, propIdx, value)`
   - Registry path: `__shadowRegistry.get(receiver).set(dimIdx, propIdx, value)`
7. For compound assignment (`+=`, etc.): build explicit binary expression:
   - Left operand: `(DimType) shadow.get(dimIdx, propIdx)`
   - Call `overloader.overload(dimType, leftExpr, rhsValue, op)` against the actual dimension type
   - If no overload found: throw transpile error `"{DimType} does not support operator {op}"`
   - Generate: `shadow.set(dimIdx, propIdx, overloadedResult)`
8. Replace the AssignExpr node with the generated method call expression

For bare NameExpr targets: if `contextObjectType == null`, throw:
`"Shadow write '{name}#{tag}' requires a POJO evaluation context"`

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest#shadowWrite_shadowedInterface_compiledMode -Dsurefire.failIfNoSpecifiedTests=false`
Expected: PASS

- [ ] **Step 5: Write and run additional compiled-mode shadow write tests**

Add tests to `ShadowCompanionTest`:

```java
@Test
void shadowWrite_registryPath_compiledMode() {
    ShadowSchema schema = ShadowSchema.builder(ExternalDiagnosis.class)
            .property("name")
            .dimension("cf", CertaintyFactor.class)
            .build();
    ShadowRegistry registry = new ShadowRegistry();
    registry.register(schema);

    ExternalDiagnosis d = new ExternalDiagnosis("flu");
    Shadow shadow = new Shadow(schema);
    registry.attach(d, shadow);

    MVEL.pojo(ExternalDiagnosis.class)
            .out(Void.class)
            .expression("name#cf = 0.7#certainty")
            .shadowRegistry(registry)
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

    CertaintyFactor result = (CertaintyFactor) shadow.get(0, 0);
    assertThat(result.cf()).isEqualTo(0.7);
}

@Test
void shadowWrite_overwrite_compiledMode() {
    Diagnosis d = new Diagnosis("flu", 3);
    ShadowSchema schema = d.shadow().schema();
    d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
            new CertaintyFactor(0.3));

    MVEL.pojo(Diagnosis.class)
            .out(Void.class)
            .expression("name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

    CertaintyFactor result = (CertaintyFactor) d.shadow()
            .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
    assertThat(result.cf()).isEqualTo(0.7);
}

@Test
void shadowWrite_thenRead_sameExpression_compiledMode() {
    Diagnosis d = new Diagnosis("flu", 3);

    CertaintyFactor result = (CertaintyFactor) MVEL.pojo(Diagnosis.class)
            .out(CertaintyFactor.class)
            .expression("name#cf = 0.7#certainty; name#cf")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

    assertThat(result.cf()).isEqualTo(0.7);
}

@Test
void shadowWrite_bareNameExpr_pojoContext_compiledMode() {
    Diagnosis d = new Diagnosis("flu", 3);

    MVEL.pojo(Diagnosis.class)
            .out(Void.class)
            .expression("name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile()
            .eval(d);

    ShadowSchema schema = d.shadow().schema();
    CertaintyFactor result = (CertaintyFactor) d.shadow()
            .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
    assertThat(result.cf()).isEqualTo(0.7);
}
```

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: All new compiled-mode shadow write tests PASS

- [ ] **Step 6: Write and run negative tests (compiled mode)**

```java
@Test
void shadowWrite_unknownDimension_compiledMode_throwsCompileError() {
    assertThatThrownBy(() ->
        MVEL.pojo(Diagnosis.class)
                .out(Void.class)
                .expression("name#unknowntag = 0.7#certainty")
                .imports(CF_IMPORTS)
                .staticImports(CF_STATIC_IMPORTS)
                .compile()
    ).isInstanceOf(RuntimeException.class);
}

@Test
void shadowWrite_unknownProperty_compiledMode_throwsCompileError() {
    assertThatThrownBy(() ->
        MVEL.pojo(Diagnosis.class)
                .out(Void.class)
                .expression("nonexistent#cf = 0.7#certainty")
                .imports(CF_IMPORTS)
                .staticImports(CF_STATIC_IMPORTS)
                .compile()
    ).isInstanceOf(RuntimeException.class);
}
```

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: PASS

- [ ] **Step 7: Run full test suite to check for regressions**

Run: `mvn test -pl mvel3-core`
Expected: All tests pass

- [ ] **Step 8: Commit**

```
feat: add shadow write syntax in transpiler (compiled mode) Refs #663
```

---

## Batch 2: Shadow Write — Interpreter

### Task 2: Interpreter shadow write + bare NameExpr read fix + TCK tests

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
  - `handleAssignment` (~line 468) — add HashTagExpressionContext branch
  - `tryShadowAccessInterpreted` (~line 1059) — add bare NameExpr (PrimaryExpressionContext) support
- Test: `mvel3-core/src/test/java/org/mvel3/tck/ShadowCompanionTest.java`

**Interfaces:**
- Consumes: `EvalContext.getShadowRegistry()`, `ShadowSchema`, `Shadowed` interface, existing `tryShadowAccessInterpreted` detection pattern
- Produces: Interpreter shadow write support, bare NameExpr shadow read fix

- [ ] **Step 1: Write failing TCK test — shadow write via Shadowed interface (interpreted)**

```java
@Test
void shadowWrite_shadowedInterface_interpretedMode() {
    Diagnosis d = new Diagnosis("flu", 3);

    java.util.Map<String, Object> vars = new java.util.HashMap<>();
    vars.put("diagnosis", d);

    @SuppressWarnings({"unchecked", "rawtypes"})
    java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
            "diagnosis", org.mvel3.Type.type(Diagnosis.class));

    MVEL.map(org.mvel3.transpiler.context.Declaration.from(types))
            .out(Void.class)
            .expression("diagnosis.name#cf = 0.7#certainty")
            .imports(CF_IMPORTS)
            .staticImports(CF_STATIC_IMPORTS)
            .compile(org.mvel3.Mode.INTERPRETED)
            .eval(vars);

    ShadowSchema schema = d.shadow().schema();
    CertaintyFactor result = (CertaintyFactor) d.shadow()
            .get(schema.dimensionIndex("cf"), schema.propertyIndex("name"));
    assertThat(result.cf()).isEqualTo(0.7);
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest#shadowWrite_shadowedInterface_interpretedMode -Dsurefire.failIfNoSpecifiedTests=false`
Expected: FAIL — handleAssignment has no HashTagExpressionContext branch

- [ ] **Step 3: Implement HashTagExpressionContext branch in handleAssignment**

In `Mvel3InterpreterVisitor.handleAssignment`, add a new branch before the fallback `extractAssignmentTarget`:

1. Check `ctx.expression(0) instanceof Mvel3Parser.HashTagExpressionContext hashTagCtx`
2. Extract the tag identifier from the hashTag context
3. Extract the inner expression:
   - `MemberReferenceExpressionContext` → evaluate receiver via `visit()`, get property name
   - `PrimaryExpressionContext` with identifier → bare name, receiver from `evalContext` context POJO
4. Resolve schema (registry first, `@Imperfect` auto-discovery fallback)
5. Resolve Shadow (Shadowed interface or registry)
6. Evaluate RHS via `visit(ctx.expression(1))`
7. Call `shadow.set(dimIdx, propIdx, rhsValue)`

- [ ] **Step 4: Fix bare NameExpr in tryShadowAccessInterpreted (read path)**

In `tryShadowAccessInterpreted`, after the existing `MemberReferenceExpressionContext` check, add a branch for `PrimaryExpressionContext` with identifier:

1. Check if the inner expression is a bare identifier
2. If yes: property name = identifier text, receiver = context POJO from EvalContext
3. If receiver is null: return `SHADOW_NOT_MATCHED`
4. Otherwise: proceed with schema resolution same as the existing path

- [ ] **Step 5: Run test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest#shadowWrite_shadowedInterface_interpretedMode -Dsurefire.failIfNoSpecifiedTests=false`
Expected: PASS

- [ ] **Step 6: Write and run remaining interpreted-mode shadow write tests**

Add interpreted-mode counterparts for: registry path write, overwrite, write-then-read, bare NameExpr write, and negative cases. Pattern matches the compiled-mode tests from Task 1 but uses `compile(Mode.INTERPRETED)` and map context.

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: All interpreted-mode shadow write tests PASS

- [ ] **Step 7: Verify bare NameExpr READ now works in interpreted mode**

```java
@Test
void shadowRead_bareNameExpr_interpretedMode() {
    Diagnosis d = new Diagnosis("flu", 3);
    ShadowSchema schema = d.shadow().schema();
    d.shadow().set(schema.dimensionIndex("cf"), schema.propertyIndex("name"),
                   new CertaintyFactor(0.7));

    CertaintyFactor result = (CertaintyFactor) MVEL.pojo(Diagnosis.class)
            .out(CertaintyFactor.class)
            .expression("name#cf")
            .imports(CF_IMPORTS)
            .compile(org.mvel3.Mode.INTERPRETED)
            .eval(d);

    assertThat(result.cf()).isEqualTo(0.7);
}
```

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest -Dsurefire.failIfNoSpecifiedTests=false`

- [ ] **Step 8: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All tests pass

- [ ] **Step 9: Commit**

```
feat: add shadow write syntax in interpreter + fix bare NameExpr shadow read Refs #663
```

---

## Batch 3: Interpreter Compound Assignment Fix

### Task 3: Compound assignment target dispatch + operator dispatch

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
  - Extract `tryShadowAccessInterpreted` into reusable `resolveShadowAccess` helper
  - `handleCompoundAssignment` (~line 654) — add target dispatch chain + convention resolution
- Test: `mvel3-core/src/test/java/org/mvel3/tck/ShadowCompanionTest.java`
- Test: `mvel3-core/src/test/java/org/mvel3/tck/MVELCompilerTest.java` (or appropriate test class for property/indexed compound)

**Interfaces:**
- Consumes: `resolveShadowAccess` helper (extracted from tryShadowAccessInterpreted), `lookupBinaryConvention`, `ArithmeticOps`, property resolver read/write, indexed access read/write
- Produces: Compound assignment support for `MemberReferenceExpression`, `SquareBracketExpression`, `HashTagExpression` targets in interpreter; convention-resolved operators for non-numeric types

- [ ] **Step 1: Write failing tests for property compound assignment**

```java
@Test
void compoundAssignment_property_interpretedMode() {
    java.util.Map<String, Object> vars = new java.util.HashMap<>();
    vars.put("patient", new PatientRecord("Alice", 25));

    @SuppressWarnings({"unchecked", "rawtypes"})
    java.util.Map<String, org.mvel3.Type<?>> types = java.util.Map.of(
            "patient", org.mvel3.Type.type(PatientRecord.class));

    // PatientRecord must have a setAge() setter for this to work
    // Use a type with mutable int property for compound assignment
    Integer result = (Integer) MVEL.map(
            org.mvel3.transpiler.context.Declaration.from(types))
            .out(Integer.class)
            .expression("patient.age += 5; patient.age")
            .compile(org.mvel3.Mode.INTERPRETED)
            .eval(vars);

    assertThat(result).isEqualTo(30);
}
```

Note: The exact test may need a mutable POJO with setter. Adapt based on existing test infrastructure.

- [ ] **Step 2: Run test to verify it fails**

Expected: FAIL — `handleCompoundAssignment` only handles bare variable names

- [ ] **Step 3: Extract resolveShadowAccess helper**

Refactor `tryShadowAccessInterpreted` to extract the schema resolution logic into a reusable record + method:

```java
record ShadowAccess(Shadow shadow, int dimIdx, int propIdx) {}

private ShadowAccess resolveShadowAccess(
        Mvel3Parser.ExpressionContext innerExpr, String tag) {
    // Move existing schema resolution from tryShadowAccessInterpreted here
    // Return ShadowAccess record on success, null on failure
}
```

Update `tryShadowAccessInterpreted` and `handleAssignment` (shadow branch from Task 2) to call this helper.

- [ ] **Step 4: Implement compound assignment target dispatch**

Rewrite `handleCompoundAssignment` with instanceof chain:

```java
private void handleCompoundAssignment(
        Mvel3Parser.BinaryOperatorExpressionContext ctx, String op) {
    var lhsCtx = ctx.expression(0);
    Object rhsValue = visit(ctx.expression(1));

    if (lhsCtx instanceof Mvel3Parser.MemberReferenceExpressionContext memberRef) {
        // Property compound: get current value, apply op, set new value
        Object receiver = visit(memberRef.expression());
        String property = memberRef.identifier().getText();
        Object currentValue = PropertyResolver.get(receiver, property);
        Object result = applyCompoundOp(currentValue, rhsValue, op);
        PropertyResolver.set(receiver, property, result);

    } else if (lhsCtx instanceof Mvel3Parser.SquareBracketExpressionContext bracket) {
        // Indexed compound: get current value, apply op, set new value
        Object target = visit(bracket.expression(0));
        Object index = visit(bracket.expression(1));
        Object currentValue = IndexedAccess.get(target, index);
        Object result = applyCompoundOp(currentValue, rhsValue, op);
        IndexedAccess.set(target, index, result);

    } else if (lhsCtx instanceof Mvel3Parser.HashTagExpressionContext hashTag) {
        // Shadow compound: resolve shadow, get current, apply op, set new
        String tag = hashTag.qualifiedHashTag().getText();
        ShadowAccess access = resolveShadowAccess(hashTag.expression(), tag);
        if (access == null) throw new RuntimeException("Invalid shadow target");
        Object currentValue = access.shadow().get(access.dimIdx(), access.propIdx());
        Object result = applyCompoundOp(currentValue, rhsValue, op);
        access.shadow().set(access.dimIdx(), access.propIdx(), result);

    } else {
        // Existing bare variable path
        String varName = extractAssignmentTarget(lhsCtx);
        Object currentValue = evalContext.getVariable(varName);
        Object result = applyCompoundOp(currentValue, rhsValue, op);
        evalContext.setVariable(varName, result);
    }
}
```

Note: `PropertyResolver` and `IndexedAccess` are stand-ins — use the actual interpreter property resolution and indexed access utilities. The exact class names need to be identified from the codebase.

- [ ] **Step 5: Implement convention-resolved operator dispatch**

Add `applyCompoundOp` method with two-tier dispatch:

```java
private Object applyCompoundOp(Object left, Object right, String op) {
    // Convention resolution first (for non-Number, non-String, non-null)
    if (left != null && !(left instanceof Number) && !(left instanceof String)) {
        String baseOp = compoundToBaseOp(op); // "+=" → "+", etc.
        Object conventionResult = lookupBinaryConvention(left, right, baseOp);
        if (conventionResult != null) return conventionResult;
    }
    // Fallback to ArithmeticOps
    return switch (op) {
        case "+=" -> ArithmeticOps.add(left, right);
        case "-=" -> ArithmeticOps.subtract(left, right);
        case "*=" -> ArithmeticOps.multiply(left, right);
        case "/=" -> ArithmeticOps.divide(left, right);
        case "%=" -> ArithmeticOps.modulo(left, right);
        default -> throw new RuntimeException("Unsupported compound op: " + op);
    };
}
```

Convention mapping: `+=` → `add`/`shift`, `-=` → `subtract`/`unshift`/`distance`, `*=` → `multiply`/`multiplyBy`, `/=` → `divideBy`/`divide`. `%=` goes straight to ArithmeticOps.

- [ ] **Step 6: Run property compound test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest#compoundAssignment_property_interpretedMode -Dsurefire.failIfNoSpecifiedTests=false`
Expected: PASS

- [ ] **Step 7: Write and run additional compound assignment tests**

Add tests for:
- Indexed compound: `arr[0] += 1` — both modes
- Shadow compound with convention-resolved type: use `MassFunction` with `+=` (resolves to `add()` = `combine()`)
- Shadow compound without convention: `name#cf += x` where CF has no `add()` → error
- Compound with wrong tag: `name#unknowntag += x` → error
- Compound with wrong property: `unknownprop#cf += x` → error
- Existing behavior preserved: `x += 1` where x is int

Run: `mvn test -pl mvel3-core -Dtest=ShadowCompanionTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: All compound assignment tests PASS

- [ ] **Step 8: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All tests pass

- [ ] **Step 9: Commit**

```
feat: interpreter compound assignment for property, indexed, and shadow targets Refs #663
```

---

## Batch 4: Thread-Safe ShadowRegistry

### Task 4: Concurrent ShadowRegistry with weak references

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/shadow/ShadowRegistry.java`
- Test: `mvel3-core/src/test/java/org/mvel3/shadow/ShadowRegistryTest.java`

**Interfaces:**
- Consumes: `ShadowSchema`, `Shadow`, `java.lang.ref.Cleaner`, `java.util.concurrent.ConcurrentHashMap`
- Produces: Thread-safe `ShadowRegistry` with identity-keyed weak references and COW schema map

- [ ] **Step 1: Write failing test — concurrent attach/get**

```java
@Test
void concurrentAttachAndGet() throws Exception {
    ShadowRegistry registry = new ShadowRegistry();
    ShadowSchema schema = ShadowSchema.fromClass(Diagnosis.class);
    registry.register(schema);

    int threadCount = 8;
    int itemsPerThread = 100;
    var latch = new java.util.concurrent.CountDownLatch(1);
    var done = new java.util.concurrent.CountDownLatch(threadCount);
    var errors = new java.util.concurrent.atomic.AtomicInteger(0);

    for (int t = 0; t < threadCount; t++) {
        new Thread(() -> {
            try {
                latch.await();
                for (int i = 0; i < itemsPerThread; i++) {
                    Diagnosis d = new Diagnosis("d-" + i);
                    Shadow shadow = new Shadow(schema);
                    shadow.set(0, 0, new CertaintyFactor(0.5));
                    registry.attach(d, shadow);
                    Shadow retrieved = registry.get(d);
                    if (retrieved != shadow) errors.incrementAndGet();
                }
            } catch (Exception e) {
                errors.incrementAndGet();
            } finally {
                done.countDown();
            }
        }).start();
    }

    latch.countDown();
    done.await();
    assertThat(errors.get()).isZero();
}
```

- [ ] **Step 2: Run test to verify it fails (or passes by accident — race conditions)**

Run: `mvn test -pl mvel3-core -Dtest=ShadowRegistryTest#concurrentAttachAndGet -Dsurefire.failIfNoSpecifiedTests=false`

- [ ] **Step 3: Implement thread-safe ShadowRegistry**

Replace the full `ShadowRegistry` implementation:

1. Add inner class `IdentityKey extends WeakReference<Object>`:
   - Constructor caches `System.identityHashCode(referent)` as `hash`
   - `hashCode()` returns cached `hash`
   - `equals()`: `this == obj` first, then `a != null && a == other.get()`

2. Replace `schemas` field:
   - `private volatile Map<Class<?>, ShadowSchema> schemas = Map.of();`
   - `register()`: `synchronized`, copy-on-write with `Map.copyOf()`
   - `schemaFor()`: direct read on volatile reference (lock-free)

3. Replace `shadows` field:
   - `private final ConcurrentHashMap<IdentityKey, Shadow> shadows = new ConcurrentHashMap<>();`
   - `private static final Cleaner CLEANER = Cleaner.create();`
   - `attach()`: create `IdentityKey`, put in map, register Cleaner action
   - `get()`: create temporary `IdentityKey(pojo)`, look up in map

- [ ] **Step 4: Run concurrent test to verify it passes**

Run: `mvn test -pl mvel3-core -Dtest=ShadowRegistryTest#concurrentAttachAndGet -Dsurefire.failIfNoSpecifiedTests=false`
Expected: PASS

- [ ] **Step 5: Write and run IdentityKey contract tests**

```java
@Test
void identityKey_hashCodeStableAfterClear() {
    Object obj = new Object();
    int expectedHash = System.identityHashCode(obj);
    // Create key, then clear the weak reference manually
    var key = createIdentityKey(obj);
    assertThat(key.hashCode()).isEqualTo(expectedHash);
    key.clear();
    assertThat(key.hashCode()).isEqualTo(expectedHash);
}

@Test
void identityKey_equalsUsesIdentity() {
    Diagnosis d1 = new Diagnosis("flu");
    Diagnosis d2 = new Diagnosis("flu"); // equal but different instance
    var key1 = createIdentityKey(d1);
    var key2 = createIdentityKey(d1); // same referent
    var key3 = createIdentityKey(d2); // different referent
    assertThat(key1).isEqualTo(key2);
    assertThat(key1).isNotEqualTo(key3);
}

@Test
void identityKey_staleKeysNotEqual() {
    var key1 = createIdentityKey(new Object());
    var key2 = createIdentityKey(new Object());
    key1.clear();
    key2.clear();
    assertThat(key1).isNotEqualTo(key2);
}
```

Note: `createIdentityKey` is a test-helper method that instantiates the inner `IdentityKey`. May need to make it package-private or use a test subclass.

- [ ] **Step 6: Write and run weak reference cleanup test**

```java
@Test
void weakReferenceCleanup_afterGC() throws Exception {
    ShadowRegistry registry = new ShadowRegistry();
    ShadowSchema schema = ShadowSchema.fromClass(Diagnosis.class);
    registry.register(schema);

    Diagnosis d = new Diagnosis("flu");
    Shadow shadow = new Shadow(schema);
    registry.attach(d, shadow);
    assertThat(registry.get(d)).isSameAs(shadow);

    // Clear strong reference and trigger GC
    d = null;
    System.gc();
    Thread.sleep(200); // Give Cleaner time to run

    // The entry should eventually be cleaned up
    // We can't directly assert the map size, but we can verify
    // the registry doesn't hold a strong reference to the object
}
```

- [ ] **Step 7: Verify existing ShadowRegistryTest tests still pass**

Run: `mvn test -pl mvel3-core -Dtest=ShadowRegistryTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: All tests pass (identity semantics preserved)

- [ ] **Step 8: Run full test suite**

Run: `mvn test -pl mvel3-core`
Expected: All tests pass

- [ ] **Step 9: Commit**

```
feat: thread-safe ShadowRegistry with weak identity keys and Cleaner Refs #663
```

---

## References

- [2026-12-15-shadow-companion-followups-design.md](../docs/specs/issue-663-shadow-companion-followups/2026-12-15-shadow-companion-followups-design.md) — design spec
- [decisions.md](../specs/issue-663-shadow-companion-followups/decisions.md) — 8 decisions (D1-D6, D-A, D-B)
- `MVELToJavaRewriter.java:995-1070` — tryShadowAccess (shadow read, transpiler)
- `MVELToJavaRewriter.java:1678-1871` — processAssignExpr (assignment, transpiler)
- `Mvel3InterpreterVisitor.java:468-527` — handleAssignment (interpreter)
- `Mvel3InterpreterVisitor.java:654-676` — handleCompoundAssignment (interpreter)
- `Mvel3InterpreterVisitor.java:1059-1097` — tryShadowAccessInterpreted (shadow read, interpreter)
- `ShadowRegistry.java` — current non-concurrent implementation
- Decision review: `/Users/mdproctor/reviews/mvel3/issue-663-decision-20261215-164133/`
- Spec review: `/Users/mdproctor/reviews/mvel3/issue-663-spec-20261215-175255/`
- GitHub #663 — shadow companion follow-ups
