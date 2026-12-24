# Tuple-Based MatchContext — Design Spec

**Issue:** mvel/mvel#716
**Date:** 2026-12-24
**Status:** Draft

## Problem

`MatchContext` uses `Map<String, Object>` with string keys and runtime `Class<T>` casts.
Every `bind()` copies the entire map. Every `get()` pays hash lookup + type check.
Both the slot positions and types are known at NFA construction time — the runtime cost
is unnecessary.

## Design Direction

Replace `MatchContext` with `BaseTuple` (Permuplate-generated). This follows the
proven approach from the Permuplate drools OOPath example, which uses `PathContext<T
extends BaseTuple>` as the traversal context and `Variable<T>` for name→index mapping.

## Three Access Tiers

BaseTuple already provides three access patterns. Users choose whichever fits:

| Tier | Method | Consumer | Type safety |
|------|--------|----------|-------------|
| Indexed | `tuple.get(0)`, `tuple.set(0, v)` | NFA engine internals | Untyped, O(1) |
| Typed positional | `tuple.getA()`, `tuple.getB()` | Guard code (known shape) | Compile-time typed |
| Record projection | `tuple.as()` with type witness | Guard code (domain names) | Compile-time typed, meaningful names |

Record projection example:
```java
record Match(Department dept, Team team, Employee emp) {}

PatternGuard guard = (input, tuple) -> {
    Match m = tuple.as();              // inferred from assignment target
    // or: Match m = tuple.<Match>as(); // explicit type witness
    return m.dept().headCount() > 10;
};
```

## Changes

### 1. PatternGuard Signature

```java
// Before
boolean test(Object input, MatchContext ctx);

// After
boolean test(Object input, BaseTuple ctx);
```

### 2. NFAState.Transition — Slot Index Replaces Binding Name

```java
// Before
public record Transition(PatternGuard guard, String bindingName, NFAState target) {}

// After
public record Transition(PatternGuard guard, int slotIndex, NFAState target) {}
```

`slotIndex = -1` means no binding (equivalent to `bindingName == null` today).

### 3. PatternNFA.compile() — Slot Assignment

First pass over steps: count `.as()` bindings in declaration order, assign slot
indices 0, 1, 2... Determine total arity N. This information is carried on the
compiled NFA (new field `int arity`).

```java
public class PatternNFA {
    private final NFAState startState;
    private final int arity;  // total binding slots

    public int arity() { return arity; }
}
```

Steps without `.as()` get `slotIndex = -1` on their transitions. Steps with `.as()`
get the next sequential index.

### 4. GraphPatternEngine — Tuple Creation and Slot Filling

#### ActiveState

```java
// Before
record ActiveState(NFAState state, MatchContext ctx) { ... }

// After
record ActiveState(NFAState state, BaseTuple ctx) { ... }
```

#### Initialization

```java
// Before
new ActiveState(nfa.startState(), MatchContext.EMPTY)

// After
new ActiveState(nfa.startState(), createEmptyTuple(nfa.arity()))
```

#### advance() — Binding

```java
// Before
if (t.bindingName() != null) {
    newCtx = newCtx.bind(t.bindingName(), input);
}

// After
if (t.slotIndex() >= 0) {
    BaseTuple newTuple = copyTuple(currentTuple);
    newTuple.set(t.slotIndex(), input);
    next.add(new ActiveState(t.target(), newTuple));
} else {
    next.add(new ActiveState(t.target(), currentTuple));
}
```

Copy-on-bind preserves correctness when NFA paths branch — multiple active states
cannot share a mutable tuple. This mirrors `RuleDefinition.copyTuple()` in the
Permuplate example.

#### Tuple Factory

Reflection-based, matching the Permuplate approach:

```java
private static BaseTuple createEmptyTuple(int size) {
    if (size == 0) return new BaseTuple.Tuple0();
    String name = BaseTuple.class.getName() + "$Tuple" + size;
    try {
        return (BaseTuple) Class.forName(name).getDeclaredConstructor().newInstance();
    } catch (ReflectiveOperationException e) {
        throw new IllegalArgumentException(
            "Arity " + size + " exceeds maximum supported tuple size", e);
    }
}

private static BaseTuple copyTuple(BaseTuple source) {
    BaseTuple copy = createEmptyTuple(source.size());
    for (int i = 0; i < source.size(); i++) {
        copy.set(i, source.get(i));
    }
    return copy;
}
```

### 5. PatternStep.as() — Unchanged at API Level

`PatternStep.as(String name)` retains its current signature. The name is still
available for diagnostics. Slot index assignment happens inside `PatternNFA.compile()`,
not at step construction time.

The name→index mapping is a compile-time concern, not stored on BaseTuple. Users who
want named access use `as()` record projection, not string lookup.

### 6. MatchContext — Removed

`MatchContext.java` is deleted. All consumers migrate:

| Before | After |
|--------|-------|
| `ctx.get("dept", Department.class)` | `tuple.getA()` or `tuple.as()` projection |
| `ctx.bind("dept", value)` | `tuple.set(slotIndex, value)` (engine internal) |
| `ctx.has("dept")` | `tuple.get(slotIndex) != null` |
| `MatchContext.EMPTY` | `createEmptyTuple(arity)` |

## Immutability Model

MatchContext was immutable (copy-on-bind). BaseTuple is mutable (set-in-place).

Correctness is preserved by **copy-on-bind**: whenever the engine writes a slot,
it copies the tuple first. This matches the Permuplate `RuleDefinition.executePipeline()`
pattern, which copies the shared mutable tuple at branch points.

The cost model shifts: MatchContext copied the entire hash map on every bind.
BaseTuple copies N fields. For typical pattern arities (2–5 bindings), this is
a constant-time operation with no hashing overhead.

## What Does Not Change

- PatternStep sealed interface and its record variants
- NFA algebra (Thompson's construction, quantifiers, groups, negation)
- GraphPatternEngine traversal structure (DFS, epsilon closure, assertion handling)
- BaseTuple template (no changes to the Permuplate source)
- Tuple arity range (Tuple0–Tuple8, generated by Permuplate)

## Testing

- Migrate existing `MatchContextTest` assertions to BaseTuple equivalents
- Migrate `PatternNFATest` and `PatternStepTest` guard invocations
- Add TCK tests demonstrating all three access tiers in guard expressions
- Verify copy-on-bind correctness with branching NFA patterns
- Verify `as()` type witnessing works in guard lambdas

## References

- mvel/mvel#709 — MatchContext implementation (current Map-based)
- `org.mvel3.units.BaseTuple` — Permuplate-generated tuple hierarchy
- `permuplate-mvn-examples/.../drools/BaseTuple.java` — original Permuplate template
- `permuplate-mvn-examples/.../drools/Variable.java` — name→index binding handle
- `permuplate-mvn-examples/.../drools/PathContext.java` — tuple context wrapper
- `permuplate-mvn-examples/.../drools/RuleDefinition.java` — OOPath pipeline execution with tuple factory and copy-on-branch
- `permuplate-mvn-examples/.../drools/TupleAsTest.java` — type witness validation
