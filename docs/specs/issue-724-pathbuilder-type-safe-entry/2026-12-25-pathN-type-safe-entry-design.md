# pathN() Type-Safe Entry — Design Spec

**Issue:** mvel/mvel#724
**Branch:** `issue-724-pathbuilder-type-safe-entry`
**Date:** 2026-12-25

## Problem

The step-by-step PathBuilder (`PathBuilder1.path().path().path()`) infers types progressively but cannot give the terminal `fn()` a fully typed tuple — Java's forward-only inference can't backward-propagate N type parameters through a chain into a final lambda's signature. The terminal receives `BaseTuple` (erased).

The `pathN()` pattern solves this by declaring all types upfront:
```java
OOPath.<Hospital>query()
    .<Department, Team, Doctor>path3()
    .path(Hospital::departments)
    .path(Department::teams)
    .path(Team::members)
    .fn((dept, team, doctor) -> dept.name() + " — " + doctor.name())
```

Both entry patterns coexist: step-by-step for simple navigation, `pathN()` for compile-time tuple safety.

## Design

### New Permuplate template: TypedPath

A single template `TypedPath.java` in `mvel3-core/src/main/permuplate/org/mvel3/oopath/` generates `TypedPath2` through `TypedPath8`.

```java
@Permute(varName = "i", from = "2", to = "8", className = "TypedPath${i}",
         inline = false, keepTemplate = false)
public class TypedPath<
    @PermuteTypeParam(varName = "k", from = "1", to = "${i}", name = "${alpha(k)}") A> {

    final List<OOPathQuery.StepDef> steps;

    TypedPath(List<OOPathQuery.StepDef> steps) {
        this.steps = steps;
    }
}
```

Each `TypedPathN` carries all N declared type parameters (`TypedPath3<A, B, C>`). The class number is the arity, not a countdown — the same instance is returned from every `path()` call.

### Self-returning path methods

`path()`, `pathArray()`, `pathSingle()` add a step and return `this`. Intermediate calls are type-erased (raw `Function1`):

```java
@SuppressWarnings("unchecked")
@PermuteReturn(className = "TypedPath${i}",
               typeArgs = "typeArgList(1, i, 'alpha')", alwaysEmit = true)
public TypedPath<A> path(Function1 traversal) {
    steps.add(PathBuilder1.makeStep(
        (a, ctx) -> (Iterable<?>) traversal.apply(a), null));
    return this;
}
```

Same pattern for `path(Function1, Predicate1)`, `pathArray(Function1)`, and `pathSingle(Function1)`.

`filter()` adds a predicate to the most recent step (AND-composed with any existing filter). Parameter types are erased (raw `Predicate` / raw `Predicate2`) — same as path(). The self-returning builder can't track which step is "current," so typed filter parameters would always resolve to the last declared type regardless of position. The runtime body is identical to PathBuilder's filter: it applies to `steps.get(steps.size() - 1)`.

### Typed terminal: fn()

`fn()` takes `FunctionN<A, B, ..., R>` with all declared types as individual arguments. Bridges to `OOPathQuery`'s internal `Function2<Object, BaseTuple, R>` via `TupleN.map()`:

```java
@SuppressWarnings("unchecked")
@PermuteBody(body = "{ return new OOPathQuery<>(new java.util.ArrayList<>(steps), null, (org.mvel3.units.Function2<Object, org.mvel3.units.BaseTuple, R>) (leaf, tuple) -> ((org.mvel3.units.BaseTuple.Tuple${i}) tuple).map(mapper)); }")
public <R> OOPathQuery<R> fn(
    @PermuteDeclr(type = "org.mvel3.units.Function${i}<${typeArgList(1, i, 'alpha')}, R>",
                  name = "mapper")
    Function1<A, R> mapper) {
    return null;
}
```

The bridge: `(leaf, tuple) -> ((TupleN) tuple).map(mapper)` — ignores `leaf` (redundant, it's already in the tuple as the last element) and uses the existing `TupleN.map(FunctionN)` bridge method on `BaseTuple`.

### Typed terminal: select()

`select()` returns `OOPathQuery<alpha(i)>` — the last declared type, same as the step-by-step builder:

```java
@SuppressWarnings({"unchecked", "varargs"})
public <T> OOPathQuery<T> select(T... v) {
    Class<T> clazz = (Class<T>) v.getClass().getComponentType();
    return new OOPathQuery<>(new java.util.ArrayList<>(steps), clazz);
}
```

No change needed from the existing PathBuilder `select()` — it already works with varargs type witness.

### Entry point: pathN() on PathBuilder1

7 hand-written methods on `PathBuilder1` (the kept template), suppressed from `PathBuilder2`–`PathBuilder8` via `@PermuteOmit(when = "true")`:

```java
@PermuteOmit(when = "true")
public <B, C> TypedPath2<B, C> path2() {
    return new TypedPath2<>(new java.util.ArrayList<>(steps));
}

@PermuteOmit(when = "true")
public <B, C, D> TypedPath3<B, C, D> path3() {
    return new TypedPath3<>(new java.util.ArrayList<>(steps));
}

// ... through path8()
```

Each `pathN()` creates a fresh `TypedPathN` with a copy of the current steps list. Type parameters are declared at the call site via type witnesses: `.<Department, Team, Doctor>path3()`.

### Generated class count

| Component | Classes |
|-----------|---------|
| TypedPath2–TypedPath8 | 7 |
| pathN() methods on PathBuilder1 | 0 (methods, not classes) |
| **Total new** | **7** |

### Runtime flow

```
OOPath.<Hospital>query()                           → PathBuilder1<Hospital>
    .<Department, Team, Doctor>path3()              → TypedPath3<Dept, Team, Doctor>
    .path(Hospital::departments)                    → TypedPath3<Dept, Team, Doctor> (self)
    .path(Department::teams)                        → TypedPath3<Dept, Team, Doctor> (self)
    .path(Team::members)                            → TypedPath3<Dept, Team, Doctor> (self)
    .fn((dept, team, dr) -> dept.name() + dr.name()) → OOPathQuery<String>
    .toList(hospital)                               → List<String>
```

At runtime, `OOPathQuery.toList()` traverses the steps, accumulates `Tuple3<Department, Team, Doctor>`, and at the terminal calls `tuple.map(mapper)` which unpacks to individual args.

## Design trade-offs

**Intermediate path() calls are not type-checked by javac.** A human could write `path3().path(wrongFn).path(wrongFn).path(wrongFn)` and it would compile. This is acceptable because:
1. `pathN()` is designed for the MVEL transpiler, not human use (issue #724)
2. The MVEL transpiler validates types during transpilation
3. The step-by-step builder (`query().path().path()`) remains available for human use with full type checking
4. The alternative (fully typed 2D matrix) requires ~46 classes

**fn() is always visible**, not just after exactly N path() calls. Calling fn() after fewer than N path() calls would produce a runtime `ClassCastException` when the tuple is cast to `TupleN`. Again, the transpiler generates the correct number of calls.

## Testing

Tests in `PathBuilderTest` (or a new `TypedPathTest`):

1. **Basic countdown** — path3() with 3 path() calls + fn(), verify typed lambda receives correct values
2. **Each arity** — path2() through path8() with the matching number of path() calls
3. **pathArray/pathSingle on countdown** — verify they work in the countdown chain
4. **filter on countdown** — element-only and context-aware filter on countdown steps
5. **fn() with complex mapping** — cross-step access via individual args (the whole point)
6. **select() on countdown** — verify it returns the last declared type
7. **Parity with step-by-step** — same query, same result, via both entry patterns

## References

- mvel/mvel#724 — issue
- mvel/mvel#725 — API parity prerequisite, binding decisions (D1–D6)
- `mvel3-core/src/main/permuplate/org/mvel3/oopath/PathBuilder.java` — existing template
- `permuplate-mvn-examples/.../drools/RuleOOPathBuilder.java` — Drools countdown reference
- `mvel3-core/src/main/permuplate/org/mvel3/units/BaseTuple.java` — TupleN.map() bridge
- `permuplate-mvn-examples/.../drools/FunctionalTemplate2.java` — NCtx functional family pattern
