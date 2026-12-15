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
   - `NameExpr` → property = name, receiver = implicit context POJO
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

**Compound assignment** works for free via `rewriteAssign`. For compound
operators (`+=`, `-=`, etc.), `rewriteAssign` desugars to
`target = target op value`:

- Getter: `shadow.get(dimIdx, propIdx)` (cast to dimension type)
- Setter: `shadow.set(dimIdx, propIdx, value)`
- Operator: `overloader.overload()` resolves via convention table

Whether compound assignment succeeds depends on the imperfect type, not
the shadow layer. `CertaintyFactor` has no `add()`, so `name#cf += x`
fails at transpile time — same as `cf += x` for a local variable.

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
`visitBinaryOperatorExpression`:

1. If `left != null && !(left instanceof Number)` → try convention
   resolution (`add` for `+`, `subtract` for `-`, etc.)
2. If no convention method → fall back to `ArithmeticOps`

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

public void register(ShadowSchema schema) {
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

### shadows Map

Replace `IdentityHashMap<Object, Shadow>` with
`ConcurrentHashMap<IdentityKey, Shadow>` + `java.lang.ref.Cleaner`.

```java
private static class IdentityKey extends WeakReference<Object> {
    private final int hash;

    IdentityKey(Object referent, ReferenceQueue<Object> queue) {
        super(referent, queue);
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
    IdentityKey key = new IdentityKey(pojo, null);
    shadows.put(key, shadow);
    CLEANER.register(pojo, () -> shadows.remove(key));
}
```

### Shadowed Thread Model

`Shadowed` is a single-owner pattern — the POJO owns its shadow, and
concurrent access to a single Shadow instance is the caller's
responsibility. `Shadow.values` (`Object[][]`) is intentionally
unsynchronized. Drools serializes access to a Shadowed POJO's shadow
within a session.

The registry's thread-safety is about concurrent access to the
*registry itself* (multiple threads looking up different POJOs), not
about concurrent access to a *single Shadow instance*.

## Item 4: `double[]` Scalar Optimization (Last — Separate Session)

### Scope: Transpiler Only

The interpreter continues using `Object[][]` via `shadow.get()`.
`tryShadowAccessInterpreted` is unchanged — it calls `shadow.get()`
which returns `Object`. No mixed dispatch in the interpreter.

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
    setFlags[dimIdx].set(propIdx);
    if (schema.isScalar(dimIdx)) {
        ((double[]) storage[dimIdx])[propIdx] = schema.extract(dimIdx, value);
    } else {
        ((Object[]) storage[dimIdx])[propIdx] = value;
    }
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

### Schema Reconstruction

`ShadowSchema` stores extract/reconstruct `MethodHandle`s for each
scalar dimension:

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

### Transpiler Co-Design

`tryShadowAccess` generates different code for scalar dimensions:

**Default (non-comparison context):**
```java
// diagnosis.name#cf → (still allocates wrapper for type safety)
new CertaintyFactor(diagnosis.shadow().getScalar(0, 0))
```

**Comparison context** (peephole optimization in `OverloadRewriter`):

The existing `toCrisp` tier-3 fallback
(OverloadRewriter.java:296-304) already converts imperfect types to
`double` for comparison against numeric values:
```java
// name#cf > 0.5 → currently:
((CertaintyFactor) shadow.get(0, 0)).toCrisp() > 0.5
// optimized:
shadow.getScalar(0, 0) > 0.5
```

The optimization replaces `((CF) shadow.get(d, p)).toCrisp()` with
`shadow.getScalar(d, p)` when the shadow access was identified as scalar
by `tryShadowAccess`. This is a peephole optimization in the comparison
rewriting pass, not a change to `tryShadowAccess` itself.

For CF-vs-CF comparisons (`name#cf > 0.5#certainty`), both sides can
be reduced to scalar:
```java
// currently:
((CertaintyFactor) shadow.get(0, 0)).compareTo(certainty("0.5")) > 0
// optimized:
shadow.getScalar(0, 0) > 0.5
```

The RHS `0.5#certainty` → `certainty("0.5")` → `new CertaintyFactor(0.5)`.
If the transpiler recognizes the pattern `new CertaintyFactor(literal).cf()`,
it can constant-fold to the literal `0.5`.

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

**Thread-safe registry:**
15. Concurrent `attach()`/`get()` from multiple threads — no data races
16. Weak reference cleanup — after POJO is GC'd, registry entry is removed
17. Schema registration concurrent with schema lookup — no data races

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
9. **Transpiler scalar comparison** — `name#cf > 0.5` generates `getScalar()` code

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
└── TCK tests 9-14

Item 3 (Thread-safe registry)
├── schemas: volatile immutable map (copy-on-write)
├── shadows: IdentityKey + ConcurrentHashMap + Cleaner
├── Document Shadowed single-owner thread model
└── Tests 15-17

Item 4 (double[] — last, separate session if needed)
├── ShadowSchema: isScalar(), extractorFor(), reconstructorFor()
├── Shadow: mixed storage, BitSet, getScalar()/setScalar()
├── Transpiler: scalar code generation in tryShadowAccess
├── Transpiler: peephole optimization in comparison rewriting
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
