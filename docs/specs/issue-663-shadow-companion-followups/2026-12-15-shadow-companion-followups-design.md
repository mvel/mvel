# Shadow Companion Follow-ups — Design Spec

**Issue:** #663
**Parent:** #611 (Imperfect Reasoning Operators) → #658 (Shadow Companion Architecture)
**Status:** Alpha
**Depends on:** #658 (shadow companion architecture — read-only, alpha)

## Overview

Extends the shadow companion architecture from read-only to read/write,
hardens the runtime for concurrent use, and adds scalar storage
optimization for transpiled expressions.

## Scope

**In scope (implementation order):**
1. Shadow write syntax — `diagnosis.name#cf = 0.7#certainty`
2. Interpreter compound assignment fix — `obj.prop += x`, `arr[i] -= y`, `name#cf += z`
3. Thread-safe ShadowRegistry — concurrent identity map with weak references
4. `double[]` scalar optimization — transpiler-only, mixed storage in Shadow

**Out of scope:**
- APT code generation (#663 checkbox — separate issue)
- `.mvel` class file support (#663 checkbox — blocked on prerequisite)
- Shadow-aware `modify()` (#663 checkbox — depends on write syntax + Drools integration)
- Junction tree sync (#663 checkbox — Bayesian network integration)
- Per-type UNKNOWN sentinels — deferred as per-type decisions

## Item 1: Shadow Write Syntax

### Transpiler

`processAssignExpr` (MVELToJavaRewriter.java:1678) gains a new instanceof
branch for `HashTagExpr` targets, after the existing `ArrayAccessExpr`,
`FieldAccessExpr`, and `NameExpr` branches.

**Detection logic** mirrors `tryShadowAccess` (line 995):

1. Extract inner expression from `HashTagExpr.getExpression()`:
   - `FieldAccessExpr` → receiver = scope, property = name
   - `NameExpr` → property = name, receiver = implicit context POJO.
     If `contextObjectType == null`, throw:
     `"Shadow write '{name}#{tag}' requires a POJO evaluation context — use '{receiver}.{name}#{tag}' syntax instead."`
   - Otherwise → not a shadow target, throw "Invalid assignment target"

2. Resolve receiver type via `calculateResolvedType()`

3. Look up `ShadowSchema` — registry first, then `@Imperfect` auto-discovery

4. Validate dimension tag and property name against schema

5. Generate write code:

**Shadowed path:**
```java
// diagnosis.name#cf = 0.7#certainty →
diagnosis.shadow().set(0, 0, certainty("0.7"))
```

**Registry path:**
```java
// diagnosis.name#cf = 0.7#certainty →
__shadowRegistry.get(diagnosis).set(0, 0, certainty("0.7"))
```

The RHS is rewritten by `rewriteNode(assignExpr.getValue())` before the
LHS is processed — same order as existing assignment handling.

**Sub-expression void limitation:** `shadow.set()` returns `void`, so
the shadow write path cannot be used as a value-producing sub-expression
(e.g., `a = (name#cf = x)` is a compile error in transpiled mode). This
is handled naturally by Java's type system and does not require special
treatment. The adjacent `NameExpr` POJO path has an acknowledged TODO
(line 1826: "call the generated method only if part of some parent") —
the shadow path does not inherit this gap because `shadow.set()` is a
standard method call, not a code-generated wrapper method.

**Compound assignment** (e.g., `name#cf += x`) requires explicit handling in
the shadow `processAssignExpr` branch — it does NOT reuse `rewriteAssign`
directly. `rewriteAssign` resolves `targetType` from the setter's parameter
type; for `shadow.set(int, int, Object)` that is `Object`, which causes
`conventionResolve` to return null (`java.lang.Object` is excluded at line 243
of `OverloadRewriter`). Shadow compound assignment needs to use the actual
dimension type, not the setter's erasure.

The shadow compound assignment path in `processAssignExpr`:
1. Build the left-side expression: `(DimType) shadow.get(dimIdx, propIdx)`
2. Call `overloader.overload(dimType, leftExpr, rhsValue, op)` to resolve
   the operator against the actual dimension type
3. If overload returns null and no convention found, fail at transpile time:
   `"{DimType} does not support operator {op}"`
4. Otherwise, generate: `shadow.set(dimIdx, propIdx, overloadedResult)`

For `name#cf += x` where `CertaintyFactor` has no `add()` method:
- `overloader.overload(CertaintyFactor, left, x, PLUS)` → no convention found
- Throws at transpile time: `"CertaintyFactor does not support operator +"`

This is the same transpile-time failure as `cf += x` for a local variable — the
shadow layer doesn't change the outcome, only the mechanism to arrive there.

### Interpreter

`handleAssignment` (Mvel3InterpreterVisitor.java:468) gains a new
`HashTagExpressionContext` branch.

**Detection** mirrors `tryShadowAccessInterpreted` (line 1059):

1. Check if LHS expression is `HashTagExpressionContext` with a
   single-identifier tag

2. Extract inner expression:
   - `MemberReferenceExpressionContext` → evaluate receiver, extract
     property name
   - `PrimaryExpressionContext` with identifier → bare `name` in POJO
     context (receiver = context POJO from EvalContext)

3. Resolve schema via registry then `@Imperfect` auto-discovery

4. Resolve Shadow via `Shadowed` interface or registry

5. Evaluate RHS, call `shadow.set(dimIdx, propIdx, value)`

**Pre-existing gap fix:** `tryShadowAccessInterpreted` currently only
handles `MemberReferenceExpressionContext`. Bare `NameExpr` in POJO
context (`name#cf` without `diagnosis.`) is unhandled for reads. Fixed
alongside writes since both share the same detection logic.

### Null Disambiguation (D1)

For the `Object[][]` storage used by items 1-3, `null` unambiguously
encodes "unset" — all current imperfect types are non-nullable Java
records. No `BitSet` is needed until item 4 (`double[]` scalar storage)
is adopted.

After `set(dim, prop, value)`, `get()` returns whatever was stored —
including `null` if the user explicitly set null. For `Object[][]`, this
is indistinguishable from "unset" at the shadow layer. For the type-driven
model (D1), imperfect types define their own sentinels if needed (e.g.,
`CertaintyFactor.UNKNOWN` for "assessed but completely uncertain").

### Write-Path Type Safety (D-B)

`shadow.set(dimIdx, propIdx, value)` accepts any `Object` without type
validation. `ClassCastException` is deferred to the read site (the
`get()` call that casts to the expected dimension type). This is
consistent with MVEL's dynamic typing and avoids `instanceof` overhead
on every `set()` call in the hot evaluation path.

**Write-site cast alternative (rejected):** The transpiler has the
dimension type at compile time and could generate a write-site cast:
```java
shadow.set(0, 0, (CertaintyFactor) wrongTypeValue)
```
This would surface type errors at the write site in compiled mode, one
step earlier. It is rejected to preserve mode parity: the interpreter
does not validate types at the write site, so wrong-type writes would
fail at different points (write vs. read) depending on mode. Deferred
ClassCastException at the read site is consistent across both modes.

**Item 4 caveat — scalar dimensions:** After Item 4, `set()` for scalar
dimensions calls `schema.extract(dimIdx, value)` which invokes the record
component accessor MethodHandle. A wrong-type value throws
`ClassCastException`/`WrongMethodTypeException` at the **write** site, not
the read site. This is an unavoidable consequence of extracting the double
for primitive storage — there is no way to defer the error without storing
a sentinel double that could silently corrupt comparisons. D-B's
deferred-error guarantee applies to non-scalar dimensions only. Scalar
dimensions validate at write time as a side effect of `double` extraction.

## Item 2: Interpreter Compound Assignment Fix

`handleCompoundAssignment` (Mvel3InterpreterVisitor.java:654) has two
orthogonal gaps:

### Target Dispatch

Currently only handles bare variable names via `extractAssignmentTarget`.
Add an instanceof chain matching `handleAssignment`:

| LHS type | Getter | Setter |
|---|---|---|
| `MemberReferenceExpressionContext` | Property resolver read | Property resolver write (setter) |
| `SquareBracketExpressionContext` | Indexed access read | Indexed access write |
| `HashTagExpressionContext` | `shadow.get(dimIdx, propIdx)` | `shadow.set(dimIdx, propIdx, value)` |
| Bare identifier (existing) | `evalContext.getVariable(name)` | `evalContext.setVariable(name, value)` |

### Operator Dispatch

Currently calls `ArithmeticOps` directly — numeric-only. `CertaintyFactor
+= CF` throws even for simple variables, despite `CF + CF` working in
binary expressions (which use `lookupBinaryConvention`).

Fix: wire `lookupBinaryConvention` into `handleCompoundAssignment` before
`ArithmeticOps` fallback. Same two-tier dispatch as
`visitBinaryOperatorExpression` with identical guards:

1. If `left != null && !(left instanceof Number) && !(left instanceof String)` → try convention
   resolution for the compound operator's base operator
2. If no convention method → fall back to `ArithmeticOps`

The `String` guard mirrors the existing `+` case in `visitBinaryOperatorExpression`
(line 376): `String` concatenation uses `ArithmeticOps.add()` not convention
resolution. Without the guard, `str += obj` hits a useless convention lookup
before falling through — functionally correct but inconsistent with the binary
expression path.

**Convention mappings by compound operator** (matching `visitBinaryOperatorExpression`):

| Compound op | Base op | Convention methods (in lookup order) |
|---|---|---|
| `+=` | `+` | `add`, `shift` |
| `-=` | `-` | `subtract`, `unshift`, `distance` |
| `*=` | `*` | `multiply`, `multiplyBy` |
| `/=` | `/` | `divideBy`, `divide` |
| `%=` | `%` | NO convention — direct `ArithmeticOps.modulo()` |

`%=` goes straight to `ArithmeticOps` with no convention attempt, matching
the binary expression path which has no convention entry for `%`.

### Shadow Read-Path Extraction

The shadow detection in `tryShadowAccessInterpreted` (40+ lines of schema
resolution) must be extracted into a reusable helper:

```java
record ShadowAccess(Shadow shadow, int dimIdx, int propIdx) {}

ShadowAccess resolveShadowAccess(ExpressionContext innerExpr, String tag) {
    // current tryShadowAccessInterpreted logic, returning structured result
}
```

Both the read path (`visitHashTagExpression`) and the compound assignment
read-step call this helper without duplication.

## Item 3: Thread-Safe ShadowRegistry

### schemas Map

Replace `HashMap<Class<?>, ShadowSchema>` with `volatile` reference to an
immutable `Map<Class<?>, ShadowSchema>`. Copy-on-write on `register()`:

```java
private volatile Map<Class<?>, ShadowSchema> schemas = Map.of();

public synchronized void register(ShadowSchema schema) {
    var copy = new HashMap<>(schemas);
    copy.put(schema.pojoClass(), schema);
    schemas = Map.copyOf(copy);
}

public ShadowSchema schemaFor(Class<?> clazz) {
    return schemas.get(clazz);
}
```

Schema registration is write-once at startup; read-many at evaluation.
`volatile` + immutable gives lock-free reads with no overhead.
`synchronized` on `register()` prevents the lost-update race where two
concurrent callers both snapshot the same `schemas`, create independent
copies, and one write silently overwrites the other.

### shadows Map

Replace `IdentityHashMap<Object, Shadow>` with
`ConcurrentHashMap<IdentityKey, Shadow>` + `java.lang.ref.Cleaner`.

```java
private static class IdentityKey extends WeakReference<Object> {
    private final int hash;

    IdentityKey(Object referent) {
        super(referent);  // no ReferenceQueue — Cleaner handles cleanup
        this.hash = System.identityHashCode(referent);
    }

    @Override
    public int hashCode() { return hash; }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof IdentityKey other)) return false;
        Object a = this.get();
        return a != null && a == other.get();
    }
}
```

**Contract:** `hashCode()` caches `System.identityHashCode()` at
construction so it remains valid after GC. `equals()` uses live-key
identity — two stale keys (both `get()` returns null) are NOT equal.

**Cleanup:** `java.lang.ref.Cleaner` (JDK 9+, standard on Java 17+)
runs cleanup callbacks automatically when GC collects the referent.
On `attach(pojo, shadow)`, register a cleaning action that removes the
stale `IdentityKey` from the `ConcurrentHashMap`.

```java
private static final Cleaner CLEANER = Cleaner.create();
private final ConcurrentHashMap<IdentityKey, Shadow> shadows = new ConcurrentHashMap<>();

public void attach(Object pojo, Shadow shadow) {
    IdentityKey key = new IdentityKey(pojo);
    shadows.put(key, shadow);
    CLEANER.register(pojo, () -> shadows.remove(key));
}

public Shadow get(Object pojo) {
    Shadow shadow = shadows.get(new IdentityKey(pojo));
    if (shadow == null) {
        throw new ShadowNotAttachedException(
                "No shadow attached to instance of " + pojo.getClass().getName() +
                " — call registry.attach(pojo, shadow) before evaluation");
    }
    return shadow;
}
```

**Lookup cost:** `get()` creates a temporary `IdentityKey` (a
`WeakReference`) per lookup. This is a small allocation (~32 bytes) in
the evaluation hot path. The alternative — a secondary
`IdentityHashMap<Object, IdentityKey>` for reuse — adds memory per POJO
and complicates cleanup. The WeakReference allocation is comparable to
boxing a primitive and is acceptable for the correctness guarantee.

### Shadowed Thread Model

`Shadowed` is a single-owner pattern — the POJO owns its shadow, and
concurrent access to a single Shadow instance is the caller's
responsibility. `Shadow.values` (`Object[][]`) is intentionally
unsynchronized.

**Shadow is NOT thread-safe for concurrent property writes.** Drools
supports parallel agenda groups (`MultithreadEvaluationOption.YES`), under
which independent rules accessing the same POJO's shadow can fire in parallel
within a session. Users who enable parallel agenda must ensure independent
rule groups access distinct POJO shadows, or add their own synchronization
around shadow access. This platform does not add synchronization to
`Shadow.values` — imperfect reasoning rule sets that benefit from parallel
evaluation should partition their fact base so each thread owns its objects.

The registry's thread-safety is about concurrent access to the
*registry itself* (multiple threads looking up different POJOs), not
about concurrent access to a *single Shadow instance*.

## Item 4: `double[]` Scalar Optimization (Last — Separate Session)

### Scope: Transpiler Only

The interpreter continues using `Object[][]` via `shadow.get()`.
`tryShadowAccessInterpreted` is unchanged — it calls `shadow.get()`
which returns `Object`. No mixed dispatch in the interpreter.

**Optimization scope:** Item 4 primarily benefits comparison-heavy code
(`shadow > threshold`). For non-comparison contexts,
`new CertaintyFactor(shadow.getScalar(0,0))` still allocates the wrapper —
only storage moves from `Object[]` to `double[]`. If rules primarily read
shadow properties and pass them as `CertaintyFactor` objects to consequents,
Item 4 provides no allocation benefit and adds storage complexity (`BitSet`,
mixed array types). The optimization is worthwhile only when comparison-heavy
rules dominate the workload.

### Scalar Dimension Detection

A dimension is "scalar" if its type is a Java record with exactly one
component of type `double`:

```java
// In ShadowSchema
private static boolean isScalarType(Class<?> dimType) {
    if (!dimType.isRecord()) return false;
    RecordComponent[] components = dimType.getRecordComponents();
    return components.length == 1 && components[0].getType() == double.class;
}
```

Scalar types: `CertaintyFactor(double cf)`, `Probability(double value)`,
`LogOdds(double logOdds)`.

Non-scalar types: `Belief(double, double, double)`,
`SubjectiveOpinion(Belief, double)`, `MassFunction<T>` (Map-based).

### Mixed Storage in Shadow

```java
public class Shadow {
    private final ShadowSchema schema;
    private final Object[] storage; // per dimension: double[] or Object[]
    private final BitSet[] setFlags; // per dimension (required for scalar dims)

    public Shadow(ShadowSchema schema) {
        this.schema = schema;
        this.storage = new Object[schema.dimensionCount()];
        this.setFlags = new BitSet[schema.dimensionCount()];
        for (int i = 0; i < schema.dimensionCount(); i++) {
            storage[i] = schema.isScalar(i)
                ? new double[schema.propertyCount()]
                : new Object[schema.propertyCount()];
            setFlags[i] = new BitSet(schema.propertyCount());
        }
    }
}
```

**General API** (backward compatible, used by interpreter and
non-optimized transpiler paths):

```java
public Object get(int dimIdx, int propIdx) {
    if (!setFlags[dimIdx].get(propIdx)) return null;
    if (schema.isScalar(dimIdx)) {
        return schema.reconstruct(dimIdx, ((double[]) storage[dimIdx])[propIdx]);
    }
    return ((Object[]) storage[dimIdx])[propIdx];
}

public void set(int dimIdx, int propIdx, Object value) {
    if (schema.isScalar(dimIdx)) {
        ((double[]) storage[dimIdx])[propIdx] = schema.extract(dimIdx, value);
    } else {
        ((Object[]) storage[dimIdx])[propIdx] = value;
    }
    setFlags[dimIdx].set(propIdx);  // AFTER successful write — extract() can throw
}
```

**Scalar fast path** (transpiler-generated code only):

```java
public double getScalar(int dimIdx, int propIdx) {
    if (!setFlags[dimIdx].get(propIdx)) {
        throw new IllegalStateException(
            "Shadow property " + schema.propertyName(propIdx) +
            "#" + schema.dimensionTag(dimIdx) + " has not been set");
    }
    return ((double[]) storage[dimIdx])[propIdx];
}

public void setScalar(int dimIdx, int propIdx, double value) {
    setFlags[dimIdx].set(propIdx);
    ((double[]) storage[dimIdx])[propIdx] = value;
}

public boolean isSet(int dimIdx, int propIdx) {
    return setFlags[dimIdx].get(propIdx);
}
```

**`getScalar()` throws for unset cells.** Returning 0.0 would silently
mislead comparisons (`x.prop#cf > 0.5` would be false for an unset CF,
implying "assessed as very uncertain," not "never assessed"). NaN
propagates but `NaN > 0.5 == false` creates silent failures. Throwing
forces explicit "is-set" checks before scalar comparisons.

### Schema Reconstruction and New ShadowSchema API (Item 4)

`ShadowSchema` gains the following new fields and methods as part of Item 4
scope. These must be enumerated explicitly because the spec's Shadow
implementation references them directly.

**New fields (populated at schema construction time):**
```java
private final boolean[] scalarFlags;    // per-dimension: isScalar?
private final String[]  propertyNames;  // already exists, now exposed via reverse lookup
private final MethodHandle[] extractors;      // null for non-scalar dims
private final MethodHandle[] reconstructors;  // null for non-scalar dims
```

**New methods:**
```java
public String propertyName(int index) { return propertyNames[index]; }

public boolean isScalar(int index) { return scalarFlags[index]; }

public double extract(int dimIdx, Object value) {
    try { return (double) extractors[dimIdx].invoke(value); }
    catch (Throwable t) { throw new RuntimeException(t); }
}

public Object reconstruct(int dimIdx, double value) {
    try { return (Object) reconstructors[dimIdx].invoke(value); }
    catch (Throwable t) { throw new RuntimeException(t); }
}
```

**MethodHandle construction** (called during `buildSchema()` for each scalar
dimension):
```java
// Extract: CertaintyFactor → double
private static MethodHandle extractorFor(Class<?> dimType) {
    return lookup.unreflect(dimType.getRecordComponents()[0].getAccessor());
}

// Reconstruct: double → CertaintyFactor
private static MethodHandle reconstructorFor(Class<?> dimType) {
    return lookup.unreflectConstructor(
        dimType.getDeclaredConstructor(double.class));
}
```

For non-scalar dimensions, `extractors[i]` and `reconstructors[i]` are null.
`isScalar(i)` guards all calls to `extract()` and `reconstruct()`.

### Transpiler Co-Design

`tryShadowAccess` generates different code for scalar dimensions based on
usage context:

**Default (non-comparison context):**
```java
// diagnosis.name#cf → still allocates wrapper for type compatibility
new CertaintyFactor(diagnosis.shadow().getScalar(0, 0))
```

**Comparison context** (context-aware emission in `tryShadowAccess`):

`tryShadowAccess` checks whether the shadow access is the direct left
operand of a `BinaryExpr` with a comparison operator (`< > <= >= == !=`)
and the right operand resolves to a numeric type. If both conditions hold
and the dimension is scalar, it emits an `isSet()` guard with the raw
scalar value directly:

```java
// name#cf > 0.5 → currently (via toCrisp fallback):
((CertaintyFactor) shadow.get(0, 0)).toCrisp() > 0.5
// after Item 4 (context-aware tryShadowAccess):
shadow.isSet(0, 0) && shadow.getScalar(0, 0) > 0.5
```

The `isSet()` guard is a compiled-mode improvement that prevents
`IllegalStateException` from `getScalar()` on unset cells. Without the
guard, `getScalar()` throws ISE; with it, the comparison evaluates to
`false` for unset properties.

**Mode divergence (known):** Pre-Item-4, both modes throw for unset
shadow comparisons — the interpreter throws NPE when `shadow.get()`
returns null and `ArithmeticOps.intCompare(null, 0.5)` reaches
`left.getClass()` (line 119). Post-Item-4, compiled mode returns
`false` via the `isSet()` guard while the interpreter still throws NPE.
This is an intentional compiled-mode improvement: `false` is the
correct semantic for "property never assessed" in a threshold comparison.
Fixing the interpreter to match (null-guard in the shadow read path
before comparison) is a pre-existing gap tracked separately — it
requires changes to `visitBinaryOperatorExpression` or
`tryShadowAccessInterpreted` that are out of scope for Item 4.

**Context detection:** `tryShadowAccess` examines its direct parent
`BinaryExpr` node. If parent is a comparison `BinaryExpr` AND the right
operand resolves to numeric AND the shadow dimension is scalar → emit
the guarded scalar form. Otherwise → emit the wrapper constructor form.

**CF-vs-CF comparisons** (`name#cf > 0.5#certainty`): the RHS
`0.5#certainty` desugars to `new CertaintyFactor(0.5)`. The transpiler
constant-folds `new CertaintyFactor(literal).cf()` → `literal`, so both
sides reduce to scalar:
```java
// optimized:
shadow.isSet(0, 0) && shadow.getScalar(0, 0) > 0.5
```

### ShadowSchema CACHE (D-A)

`ShadowSchema.CACHE` is global per class. The transpiler bakes dimension
and property indices as integer literals at compile time
(MVELToJavaRewriter.java:1054-1062). Registering a schema with different
dimension ordering at runtime against already-compiled transpiled
expressions would read the wrong dimension — this is a deployment
constraint, not a bug. The compile-time registry determines indices for
all runtime sessions using that compiled expression.

## Testing Strategy

### TCK Tests (ShadowCompanionTest)

Theme: medical diagnosis system with uncertain findings.

**Write path — Shadowed interface:**
1. `diagnosis.name#cf = 0.7#certainty` — set, then read back — both modes
2. `diagnosis.name#cf = 0.7#certainty; diagnosis.name#cf` — write then read in one expression — both modes
3. Overwrite: set twice, second value wins — both modes

**Write path — registry path:**
4. Same three tests on an unannotated POJO via ShadowRegistry — both modes

**Write path — bare NameExpr (POJO context):**
5. `name#cf = 0.7#certainty` — bare property in POJO evaluator — both modes (also fixes the pre-existing read gap)

**Write path — negative:**
6. Write to unknown dimension tag → transpiler: compile error; interpreter: runtime error
7. Write to unknown property → transpiler: compile error; interpreter: runtime error
8. Write wrong type (e.g., String into CF dimension) → ClassCastException deferred to read site

**Compound assignment:**
9. `name#cf = name#cf combine otherCf` — not compound assignment, but infix operator + simple write — both modes
10. `x += 1` where x is a simple int variable — existing behavior preserved
11. `obj.prop += 1` where prop is int — currently broken, now works — both modes
12. `arr[0] += 1` — currently broken, now works — both modes
13. `name#cf += x` where CF has no `add()` → transpiler: compile error; interpreter: runtime error — both modes
14. Convention resolution in compound: type with `add()` → `x += y` works — both modes
15. `name#unknowntag += x` — wrong dimension tag → transpiler: compile error; interpreter: `IllegalArgumentException` from schema lookup — both modes
16. `unknownprop#cf += x` — wrong property name → transpiler: compile error; interpreter: `IllegalArgumentException` from schema lookup — both modes

**Thread-safe registry:**
17. Concurrent `attach()`/`get()` from multiple threads — no data races
18. Weak reference cleanup — after POJO is GC'd, registry entry is removed
19. Schema registration concurrent with schema lookup — no data races

### Unit Tests

1. **Shadow.isSet()** — unset returns false, set returns true, re-set still true
2. **ShadowRegistry thread safety** — concurrent attach/get/register
3. **IdentityKey** — hashCode stable after GC, equals contract (live keys, stale keys)
4. **lookupBinaryConvention in compound assignment** — test with `MassFunction` (`+=` resolves to `add()` = `combine()`), `Probability` (`*=` resolves to `multiply()` = `and()`), and confirm `CertaintyFactor` (`+=`) fails gracefully (no `add()` method)

### Item 4 Tests (double[] — separate session)

5. **Shadow mixed storage** — scalar dimension uses double[], non-scalar uses Object[]
6. **getScalar() on unset cell** → `IllegalStateException`
7. **get() on scalar dimension** — reconstructs wrapper correctly
8. **set() on scalar dimension** — extracts double correctly
9. **Transpiler scalar comparison** — `name#cf > 0.5` generates `isSet()` guard + `getScalar()` code

## Implementation Order

```
Item 1 (Shadow write)
├── Transpiler: HashTagExpr branch in processAssignExpr
├── Interpreter: HashTagExpressionContext branch in handleAssignment
├── Interpreter: fix bare NameExpr in tryShadowAccessInterpreted
└── TCK tests 1-8

Item 2 (Interpreter compound assignment)
├── Extract tryShadowAccessInterpreted into resolveShadowAccess helper
├── Add target dispatch chain to handleCompoundAssignment
├── Wire lookupBinaryConvention into handleCompoundAssignment
└── TCK tests 9-16

Item 3 (Thread-safe registry)
├── schemas: volatile immutable map (copy-on-write, synchronized register)
├── shadows: IdentityKey + ConcurrentHashMap + Cleaner + updated get()
├── Document Shadowed single-owner thread model (parallel-agenda warning)
└── Tests 17-19

Item 4 (double[] — last, separate session if needed)
├── ShadowSchema: isScalar(), extractorFor(), reconstructorFor(), propertyName()
├── Shadow: mixed storage, BitSet, getScalar()/setScalar()
├── Transpiler: context-aware scalar code generation in tryShadowAccess
├── Transpiler: isSet() guard in comparison context
└── Tests 5-9
```

## References

- #658 shadow companion architecture spec (`docs/specs/issue-658-shadow-companion-arch/`)
- `Shadow.java`, `ShadowSchema.java`, `ShadowRegistry.java`, `Shadowed.java` — current shadow layer
- `MVELToJavaRewriter.java:995-1070` — `tryShadowAccess` (shadow read, transpiler)
- `MVELToJavaRewriter.java:1678-1871` — `processAssignExpr` (assignment handling, transpiler)
- `Mvel3InterpreterVisitor.java:468-527` — `handleAssignment` (interpreter)
- `Mvel3InterpreterVisitor.java:654-676` — `handleCompoundAssignment` (interpreter)
- `Mvel3InterpreterVisitor.java:1059-1097` — `tryShadowAccessInterpreted` (shadow read, interpreter)
- `OverloadRewriter.java:296-304` — `toCrisp` tier-3 comparison fallback
- `CertaintyFactor.java`, `Probability.java`, `LogOdds.java` — scalar imperfect types
- `MassFunction.java:174-176` — `add = combine` alias
- Decision review: `/Users/mdproctor/reviews/mvel3/issue-663-decision-20261215-164133/`
- Decisions: `specs/issue-663-shadow-companion-followups/decisions.md`
