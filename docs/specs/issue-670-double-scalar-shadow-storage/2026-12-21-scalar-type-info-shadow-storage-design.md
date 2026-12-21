# ScalarTypeInfo + Primitive Shadow Storage — Design Spec

**Issue:** #670
**Parent:** #611 (Imperfect Reasoning Operators) → #658 (Shadow Companion Architecture)
**Depends on:** #663 (shadow companion follow-ups — items 1-3 landed)
**Status:** Alpha

## Overview

Introduces `ScalarTypeInfo` as a core type-system concept: a descriptor that
captures "this Java record wraps a single primitive." Three initial consumers:

1. **Shadow storage** — primitive arrays instead of `Object[]` per dimension
2. **Transpiler comparisons** — direct primitive emission replacing `toCrisp()` tier-3
3. **Interpreter comparisons** — cached MethodHandle replacing reflective `toCrisp()` per call

Restructures `Shadow` from a single class to an interface with two
implementations optimized for the common single-dimension case.

## 1. ScalarTypeInfo

**Package:** `org.mvel3.util`

A descriptor (not a container) for Java records that wrap a single primitive.

### Lane Classification

```java
public enum PrimitiveLane {
    DOUBLE,   // double, float
    LONG,     // long, int, short, byte, char
    BOOLEAN   // boolean
}
```

Widening rules:
- `float` → `DOUBLE` (lossless promotion)
- `int`, `short`, `byte`, `char` → `LONG` (lossless promotion)
- `boolean` → `BOOLEAN` (no widening available)

### API

```java
public class ScalarTypeInfo {
    private final Class<?> wrapperType;
    private final Class<?> primitiveType;
    private final PrimitiveLane lane;
    private final String componentName;
    private final MethodHandle extractor;      // wrapper → primitive
    private final MethodHandle reconstructor;  // primitive → wrapper

    public static ScalarTypeInfo of(Class<?> type);  // null if not scalar
    
    public PrimitiveLane lane();
    public double extractDouble(Object wrapper);
    public long extractLong(Object wrapper);
    public boolean extractBoolean(Object wrapper);
    public Object reconstruct(double value);   // DOUBLE lane
    public Object reconstruct(long value);     // LONG lane
    public Object reconstruct(boolean value);  // BOOLEAN lane
}
```

### Detection Logic

A type is scalar if:
1. It is a Java `record`
2. It has exactly one record component
3. That component's type is a primitive (`double`, `float`, `long`, `int`,
   `short`, `byte`, `char`, `boolean`)

```java
public static ScalarTypeInfo of(Class<?> type) {
    if (!type.isRecord()) return null;
    RecordComponent[] components = type.getRecordComponents();
    if (components.length != 1) return null;
    Class<?> componentType = components[0].getType();
    if (!componentType.isPrimitive()) return null;
    return CACHE.computeIfAbsent(type, ScalarTypeInfo::build);
}
```

### MethodHandle Construction

```java
private static ScalarTypeInfo build(Class<?> type) {
    RecordComponent rc = type.getRecordComponents()[0];
    Class<?> prim = rc.getType();
    PrimitiveLane lane = laneFor(prim);

    // Extract: CertaintyFactor → double (via record accessor)
    MethodHandle extractor = MethodHandles.publicLookup()
        .unreflect(rc.getAccessor());

    // Widen if needed: float → double, int → long
    extractor = widenExtractor(extractor, lane);

    // Reconstruct: double → CertaintyFactor (via canonical constructor)
    MethodHandle reconstructor = MethodHandles.publicLookup()
        .unreflectConstructor(type.getDeclaredConstructor(prim));

    return new ScalarTypeInfo(type, prim, lane, rc.getName(),
                              extractor, reconstructor);
}
```

For widened types (e.g., `float` component stored in `DOUBLE` lane), the
extractor MethodHandle is adapted via `MethodHandles.explicitCastArguments`
to return the lane's widened type. The reconstructor accepts the original
primitive type — the caller narrows before calling (e.g., `(float) doubleVal`).

### Caching

```java
private static final ConcurrentHashMap<Class<?>, ScalarTypeInfo> CACHE =
    new ConcurrentHashMap<>();
```

Same pattern as `ShadowSchema.CACHE`. Once computed, never evicted — scalar
type classification is immutable for a given class.

## 2. Shadow Interface + Two Implementations

### Interface

`Shadow` becomes an interface. The current `Shadow` class is replaced.

```java
public interface Shadow {
    ShadowSchema schema();

    // General API (backward compatible — interpreter uses these)
    Object get(int dimIdx, int propIdx);
    void set(int dimIdx, int propIdx, Object value);

    // Scalar fast path (transpiler-generated code)
    double getScalarDouble(int dimIdx, int propIdx);
    void setScalarDouble(int dimIdx, int propIdx, double value);
    long getScalarLong(int dimIdx, int propIdx);
    void setScalarLong(int dimIdx, int propIdx, long value);
    boolean getScalarBoolean(int dimIdx, int propIdx);
    void setScalarBoolean(int dimIdx, int propIdx, boolean value);

    // Null disambiguation
    boolean isSet(int dimIdx, int propIdx);

    // Factory
    static Shadow create(ShadowSchema schema) {
        return schema.dimensionCount() == 1
            ? new SingleDimShadow(schema)
            : new MultiDimShadow(schema);
    }
}
```

### SingleDimShadow

Optimized for the common case: one imperfect dimension per POJO.

Storage is flat — no outer array indirection. For a scalar dimension, a
primitive array; for a non-scalar dimension, an `Object[]`.

```java
class SingleDimShadow implements Shadow {
    private final ShadowSchema schema;
    private final Object storage;    // double[] | long[] | boolean[] | Object[]
    private final BitSet setFlags;   // only for primitive lanes

    SingleDimShadow(ShadowSchema schema) {
        this.schema = schema;
        ScalarTypeInfo info = schema.scalarInfo(0);
        if (info != null) {
            this.storage = switch (info.lane()) {
                case DOUBLE  -> new double[schema.propertyCount()];
                case LONG    -> new long[schema.propertyCount()];
                case BOOLEAN -> new boolean[schema.propertyCount()];
            };
            this.setFlags = new BitSet(schema.propertyCount());
        } else {
            this.storage = new Object[schema.propertyCount()];
            this.setFlags = null;  // Object[] uses null for unset
        }
    }

    @Override
    public Object get(int dimIdx, int propIdx) {
        assert dimIdx == 0;
        ScalarTypeInfo info = schema.scalarInfo(0);
        if (info != null) {
            if (!setFlags.get(propIdx)) return null;
            return switch (info.lane()) {
                case DOUBLE  -> info.reconstruct(((double[]) storage)[propIdx]);
                case LONG    -> info.reconstruct(((long[]) storage)[propIdx]);
                case BOOLEAN -> info.reconstruct(((boolean[]) storage)[propIdx]);
            };
        }
        return ((Object[]) storage)[propIdx];
    }

    @Override
    public void set(int dimIdx, int propIdx, Object value) {
        assert dimIdx == 0;
        ScalarTypeInfo info = schema.scalarInfo(0);
        if (info != null) {
            switch (info.lane()) {
                case DOUBLE  -> ((double[]) storage)[propIdx] = info.extractDouble(value);
                case LONG    -> ((long[]) storage)[propIdx] = info.extractLong(value);
                case BOOLEAN -> ((boolean[]) storage)[propIdx] = info.extractBoolean(value);
            }
            setFlags.set(propIdx);  // AFTER successful extract
        } else {
            ((Object[]) storage)[propIdx] = value;
        }
    }

    @Override
    public double getScalarDouble(int dimIdx, int propIdx) {
        assert dimIdx == 0;
        if (setFlags != null && !setFlags.get(propIdx)) {
            throw new IllegalStateException(
                "Shadow property " + schema.propertyName(propIdx) +
                "#" + schema.dimensionTag(0) + " has not been set");
        }
        return ((double[]) storage)[propIdx];
    }

    @Override
    public void setScalarDouble(int dimIdx, int propIdx, double value) {
        assert dimIdx == 0;
        ((double[]) storage)[propIdx] = value;
        setFlags.set(propIdx);
    }

    // analogous for getScalarLong, setScalarLong, getScalarBoolean, setScalarBoolean

    @Override
    public boolean isSet(int dimIdx, int propIdx) {
        assert dimIdx == 0;
        if (setFlags == null) {
            return ((Object[]) storage)[propIdx] != null;
        }
        return setFlags.get(propIdx);
    }
}
```

### MultiDimShadow

For POJOs with multiple imperfect dimensions. Each dimension gets its own
typed array based on its `ScalarTypeInfo`.

```java
class MultiDimShadow implements Shadow {
    private final ShadowSchema schema;
    private final Object[] storage;    // per dim: double[] | long[] | boolean[] | Object[]
    private final BitSet[] setFlags;   // per dim (null entry for non-scalar dims)

    MultiDimShadow(ShadowSchema schema) {
        this.schema = schema;
        int dims = schema.dimensionCount();
        this.storage = new Object[dims];
        this.setFlags = new BitSet[dims];
        for (int i = 0; i < dims; i++) {
            ScalarTypeInfo info = schema.scalarInfo(i);
            if (info != null) {
                storage[i] = switch (info.lane()) {
                    case DOUBLE  -> new double[schema.propertyCount()];
                    case LONG    -> new long[schema.propertyCount()];
                    case BOOLEAN -> new boolean[schema.propertyCount()];
                };
                setFlags[i] = new BitSet(schema.propertyCount());
            } else {
                storage[i] = new Object[schema.propertyCount()];
                setFlags[i] = null;
            }
        }
    }

    // get/set/getScalar*/setScalar*/isSet follow same pattern
    // as SingleDimShadow but index into storage[dimIdx]
}
```

### ShadowSchema Additions

`ShadowSchema` delegates scalar detection to `ScalarTypeInfo`:

```java
// New field
private final ScalarTypeInfo[] scalarInfos;  // per dimension, null if non-scalar

// Populated in buildSchema()
for (int i = 0; i < dims.size(); i++) {
    scalarInfos[i] = ScalarTypeInfo.of(dimTypes[i]);
}

// New methods
public ScalarTypeInfo scalarInfo(int dimIdx) { return scalarInfos[dimIdx]; }
public boolean isScalar(int dimIdx) { return scalarInfos[dimIdx] != null; }
public String propertyName(int index) { return propertyNames[index]; }
```

### Key Constraint

`setFlags` must be set AFTER the successful storage write. If `extractDouble()`
throws (wrong type passed), the flag must not be set — the cell remains in the
"unset" state. This is why `set()` calls `extract` first, then `setFlags.set()`.

For `setScalarDouble()`, the caller passes a raw `double` — no extraction, no
exception possible — so `setFlags.set()` can follow immediately.

## 3. Transpiler Changes

### tryShadowAccess (MVELToJavaRewriter.java:1022)

After resolving the schema and indices, check `schema.isScalar(dimIdx)`:

**Scalar dimension — comparison context:**

`tryShadowAccess` checks whether the hash-tag expression is the direct left
operand of a `BinaryExpr` with a comparison operator (`< > <= >= == !=`) and
the right operand resolves to a numeric type. If both conditions hold:

```java
// name#cf > 0.5 →
diagnosis.shadow().isSet(0, 0) && diagnosis.shadow().getScalarDouble(0, 0) > 0.5
```

The `isSet()` guard prevents `IllegalStateException` from `getScalarDouble()`
on unset cells. Without the guard, `getScalarDouble()` throws; with it, the
comparison evaluates to `false` for unset properties.

**Scalar dimension — non-comparison context:**

```java
// name#cf → still allocates wrapper for type compatibility
new CertaintyFactor(diagnosis.shadow().getScalarDouble(0, 0))
```

**Non-scalar dimension:** unchanged — `(DimType) shadow.get(dimIdx, propIdx)`.

**Concrete type emission:** The transpiler knows the dimension count at compile
time from the schema. It generates calls against `SingleDimShadow` or
`MultiDimShadow` directly, not the `Shadow` interface — avoiding virtual
dispatch in compiled mode.

### OverloadRewriter tier-3 (line 296-303)

Currently:
```java
if (COMPARISON_OPS.contains(op) && rightType != null && isNumericType(rightType)) {
    // scan for toCrisp() method, emit: left.toCrisp() > right
}
```

Replace with `ScalarTypeInfo` check:
```java
if (COMPARISON_OPS.contains(op) && rightType != null && isNumericType(rightType)) {
    ScalarTypeInfo info = ScalarTypeInfo.of(leftClass);
    if (info != null && info.lane() == PrimitiveLane.DOUBLE) {
        // emit: left.<componentName>() > right
        MethodCallExpr accessorCall = new MethodCallExpr(info.componentName());
        accessorCall.setScope(left.clone());
        return new BinaryExpr(accessorCall, right.clone(), op);
    }
    // fall back to toCrisp() scan for non-scalar types with toCrisp
}
```

This emits `left.cf()` (the actual record accessor) instead of `left.toCrisp()`.
For scalar types, the record accessor IS the extraction — no convention method
needed. For non-scalar types that implement `toCrisp()` (e.g., `FuzzyValue`),
the existing scan remains as fallback.

## 4. Interpreter toCrisp Elimination

### ArithmeticOps.intCompare (lines 117-134)

Currently:
```java
if (right instanceof Number nr) {
    java.lang.reflect.Method toCrisp = left.getClass().getMethod("toCrisp");
    Object crispValue = toCrisp.invoke(left);
    ...
}
```

Replace with:
```java
if (right instanceof Number nr) {
    ScalarTypeInfo info = ScalarTypeInfo.of(left.getClass());
    if (info != null && info.lane() == PrimitiveLane.DOUBLE) {
        return Double.compare(info.extractDouble(left), nr.doubleValue());
    }
    // fall back to toCrisp scan for non-scalar types
}
```

`ScalarTypeInfo.of()` is cached — first call per type resolves, subsequent
calls return the cached descriptor. `extractDouble()` uses a cached
MethodHandle — zero reflection, zero boxing on the extraction path.

The `toCrisp()` reflective fallback remains for non-scalar types that
implement `toCrisp()` (e.g., `FuzzyValue` with two double fields). These
types are not scalar records, so `ScalarTypeInfo.of()` returns null, and the
existing path handles them. A future issue could cache the `toCrisp` Method
object to avoid repeated `getMethod()`, but that's incremental.

## 5. Mode Divergence

**Post-implementation, compiled mode returns `false` for unset shadow comparisons** via the `isSet()` guard, while the interpreter throws NPE when
`shadow.get()` returns null and `ArithmeticOps.intCompare(null, 0.5)` reaches
`left.getClass()`.

This is an intentional compiled-mode improvement: `false` is the correct
semantic for "property never assessed" in a threshold comparison. Fixing the
interpreter to match is a pre-existing gap tracked separately.

## Testing Strategy

### TCK Tests (ShadowCompanionTest)

Theme: medical diagnosis system with uncertain findings.

**Scalar storage:**
1. Write scalar value, read back via `get()` — reconstructs wrapper correctly
2. Write scalar value, compare via `getScalarDouble()` — returns raw primitive
3. `getScalarDouble()` on unset cell → `IllegalStateException`
4. `isSet()` returns false before write, true after write
5. Mixed dimensions: scalar CF + non-scalar Belief on same POJO — each uses
   correct storage type

**Transpiler scalar comparison:**
6. `name#cf > 0.5` generates `isSet()` guard + `getScalarDouble()` code
7. `name#cf > 0.5` on unset property evaluates to `false` (not exception)
8. CF-vs-CF comparison: `name#cf > 0.5#certainty` both sides reduce to scalar

**ScalarTypeInfo integration:**
9. `CertaintyFactor` comparison with numeric — uses `extractDouble`, no reflection
10. `Probability` comparison with numeric — same path
11. `FuzzyValue` comparison — falls back to `toCrisp()` (non-scalar, 2 components)

**SingleDim vs MultiDim:**
12. Single-dimension POJO gets `SingleDimShadow`
13. Multi-dimension POJO gets `MultiDimShadow`
14. Both produce identical results for the same operations

### Unit Tests

1. `ScalarTypeInfo.of(CertaintyFactor.class)` — lane=DOUBLE, extracts cf
2. `ScalarTypeInfo.of(Probability.class)` — lane=DOUBLE, extracts value
3. `ScalarTypeInfo.of(Belief.class)` — returns null (3 components)
4. `ScalarTypeInfo.of(String.class)` — returns null (not a record)
5. `ScalarTypeInfo.of(hypothetical LongWrapper.class)` — lane=LONG
6. `ScalarTypeInfo.of(hypothetical BoolWrapper.class)` — lane=BOOLEAN
7. Widening: `ScalarTypeInfo.of(FloatWrapper.class)` — lane=DOUBLE
8. `SingleDimShadow` — scalar storage uses correct array type
9. `MultiDimShadow` — mixed scalar/non-scalar dimensions

## Implementation Order

```
1. ScalarTypeInfo (org.mvel3.util)
├── PrimitiveLane enum
├── Detection, MethodHandle construction, caching
├── extractDouble/extractLong/extractBoolean
├── reconstruct overloads
└── Unit tests

2. ShadowSchema additions
├── scalarInfos array populated from ScalarTypeInfo
├── scalarInfo(dimIdx), isScalar(dimIdx), propertyName(idx)
└── Unit tests

3. Shadow interface + implementations
├── Shadow interface (replaces class)
├── SingleDimShadow
├── MultiDimShadow
├── Shadow.create() factory
├── Update all Shadow construction sites
└── TCK tests for storage correctness

4. ArithmeticOps.intCompare fix
├── ScalarTypeInfo check before toCrisp fallback
└── TCK tests for scalar comparison without reflection

5. Transpiler: tryShadowAccess scalar emission
├── Comparison context: isSet() guard + getScalarDouble()
├── Non-comparison context: wrapper reconstruction
├── Concrete type emission (SingleDimShadow/MultiDimShadow)
└── TCK tests for transpiled scalar comparisons

6. OverloadRewriter tier-3
├── ScalarTypeInfo check emitting record accessor
├── toCrisp fallback preserved for non-scalar
└── TCK tests for direct accessor emission
```

## References

- #663 spec §Item 4 (`docs/specs/issue-663-shadow-companion-followups/`)
- #658 shadow companion architecture spec
- `Shadow.java` — current single class, `Object[][]` storage
- `ShadowSchema.java` — dimension types, property/dimension indices, CACHE
- `ShadowRegistry.java` — thread-safe registry (landed in #663)
- `MVELToJavaRewriter.java:1022-1098` — `tryShadowAccess`
- `OverloadRewriter.java:296-303` — `toCrisp()` tier-3 comparison fallback
- `ArithmeticOps.java:117-134` — reflective `toCrisp()` per call
- `CertaintyFactor.java` — `record CertaintyFactor(double cf)`
- `Probability.java` — `record Probability(double value)`
- `LogOdds.java` — `record LogOdds(double logOdds)`
- Decisions: `specs/issue-670-double-scalar-shadow-storage/decisions.md`
