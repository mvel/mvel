# Unify Graph & Temporal Patterns — Design Spec

**Issue:** mvel/mvel#709
**Date:** 2026-12-23
**Status:** Draft

## Overview

Extend the OOPath pattern algebra with variable binding, correlation,
and negation — the non-temporal constructs that CEP requires. This
validates the algebra is extensible before temporal operators (within,
after, windows) are layered on by Drools.

The changes touch four things:
1. A new `MatchContext` type that carries named bindings through NFA
   traversal
2. A new `PatternGuard` functional interface replacing `Predicate<Object>`
3. A `.as(name)` binding method on `PatternStep`
4. A new `NegationStep` variant in the `PatternStep` sealed hierarchy

## MatchContext

Immutable, copy-on-write map of named bindings. Each active NFA path
carries its own instance. When an NFA transition fires on a step with
a binding name, a new MatchContext is created with the value added.

```java
public final class MatchContext {

    public static final MatchContext EMPTY = new MatchContext(Map.of());

    private final Map<String, Object> bindings;

    private MatchContext(Map<String, Object> bindings) {
        this.bindings = bindings;
    }

    public MatchContext bind(String name, Object value) {
        var copy = new LinkedHashMap<>(bindings);
        copy.put(name, value);
        return new MatchContext(Map.copyOf(copy));
    }

    public Object get(String name) {
        return bindings.get(name);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String name, Class<T> type) {
        return type.cast(bindings.get(name));
    }

    public boolean has(String name) {
        return bindings.containsKey(name);
    }

    public Map<String, Object> bindings() {
        return bindings;
    }
}
```

**Temporal layering:** When temporal comes, `MatchContext.bind()` can
be extended to `bind(String name, Object value, long timestamp)` or
the value can be wrapped in a `BoundValue(Object value, long timestamp)`
record. The immutable copy-on-write model means concurrent stream
processing paths are safe by construction.

## PatternGuard

Replaces `Predicate<Object>` throughout the pattern algebra. Every guard
receives both the current input and the accumulated MatchContext.

```java
@FunctionalInterface
public interface PatternGuard {

    boolean test(Object input, MatchContext ctx);

    static PatternGuard of(Predicate<Object> predicate) {
        return (input, ctx) -> predicate.test(input);
    }

    PatternGuard ALWAYS_TRUE = (input, ctx) -> true;
}
```

The `of()` adapter bridges existing `Predicate<Object>` usage. All
existing tests and patterns that use simple predicates call
`PatternGuard.of(predicate)` or use the convenience methods on
PatternStep that accept both forms.

### Changes to PatternStep

Every record variant changes `Predicate<Object> predicate` to
`PatternGuard guard`. The `where()` method gains an overload:

```java
PatternStep where(PatternGuard guard);
PatternStep where(Predicate<Object> predicate);  // convenience, calls PatternGuard.of()
```

The static `ALWAYS_TRUE` moves from `PatternStep` to `PatternGuard`.

### Changes to NFAState.Transition

```java
// Before
public record Transition(Predicate<Object> guard, NFAState target) {}

// After
public record Transition(PatternGuard guard, String bindingName, NFAState target) {}
```

The `bindingName` is nullable. When non-null, the NFA executor writes
the matched value to MatchContext under that name after the guard
passes.

## Binding via .as()

Add to `PatternStep` interface:

```java
String bindingName();
PatternStep as(String name);
```

Each record variant gains a `String bindingName` field (nullable).
The `.as()` method returns a copy with the binding name set.

Usage:

```java
PatternStep.type(Department.class).as("dept").star(),
PatternStep.select(Employee.class).as("emp")
    .where((input, ctx) -> {
        Department dept = (Department) ctx.get("dept");
        Employee emp = (Employee) input;
        return emp.salary() > 50000 && dept.name().equals("Engineering");
    })
```

The NFA compiler reads `bindingName()` from each step and passes it
to `NFAState.Transition` during fragment construction. The executor
calls `ctx.bind(name, matchedValue)` after a successful transition
when the name is non-null.

## NegationStep

A new variant in the `PatternStep` sealed hierarchy:

```java
record NegationStep(List<PatternStep> negated, Quantifier quantifier,
                    PatternGuard guard, String bindingName) implements PatternStep {
    // fluent methods: star(), plus(), optional(), times(), range(), where(), as()
}

static NegationStep not(PatternStep... steps) {
    return new NegationStep(List.of(steps), Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
}

static NegationStep not(List<PatternStep> steps) {
    return new NegationStep(steps, Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
}
```

### Quantifier Constraint

NegationStep is a point assertion — it checks a condition at the
current position without consuming input. Quantifiers (star, plus,
times, range) are not meaningful on negation. The fluent quantifier
methods on NegationStep throw `UnsupportedOperationException`. Only
`where()` and `as()` are supported.

### NFA Construction

Negation is a zero-width assertion — it checks the children of the
current node without advancing the main NFA.

**Semantics in graph traversal:** When the NFA reaches a negation
step at some node N, it evaluates the sub-NFA against N's children
(the nodes reachable from N via DataAccessor properties). If any
child path matches the negated sub-pattern, the assertion fails and
this NFA path dies. If no child matches, the assertion passes and
the main NFA advances past the negation. The negation does not
consume N — the next step sees the same children N would have
exposed.

**CEP analogy:** In a temporal stream, "A not-followed-by B"
checks future events. In a graph, "not-followed-by B" checks
the next level of children — the spatial equivalent of "future."

`PatternNFA.buildNegationFragment()`:

1. Build the sub-NFA from the negated steps (reusing `buildFragment`)
2. Create a start state and an accept state
3. The start state gets an **assertion transition**: a special
   transition type that runs the sub-NFA against the children
4. If the sub-NFA matches any child path, the assertion fails — the
   main NFA path dies
5. If the sub-NFA matches nothing, the assertion succeeds — advance
   to the accept state via epsilon

### NFAState Extension

Add assertion transitions alongside regular transitions:

```java
public record AssertionTransition(PatternNFA subNfa, boolean negated, NFAState onPass) {}

private final List<AssertionTransition> assertions = new ArrayList<>();

public void addAssertion(PatternNFA subNfa, boolean negated, NFAState onPass) {
    assertions.add(new AssertionTransition(subNfa, negated, onPass));
}

public List<AssertionTransition> assertions() {
    return assertions;
}
```

The `negated` flag on `AssertionTransition` allows future positive
lookahead (`assert-is`) using the same mechanism. For now only
`negated=true` is used.

### Executor Logic

In `GraphPatternEngine.advance()`, after processing regular
transitions, process assertion transitions:

```java
for (ActiveState as : activeStates) {
    for (NFAState.AssertionTransition a : as.state().assertions()) {
        List<Object> children = getChildren(currentNode);
        boolean subMatches = runSubNfa(a.subNfa(), children, as.ctx());
        if (a.negated() && !subMatches) {
            next.add(new ActiveState(a.onPass(), as.ctx()));
        } else if (!a.negated() && subMatches) {
            next.add(new ActiveState(a.onPass(), as.ctx()));
        }
    }
}
```

`runSubNfa()` runs the sub-NFA against the children as a quick
check — it only needs to find one accepting path, not enumerate all
matches. This is bounded because the sub-pattern is typically short
(one or two steps).

### Usage

```java
// Department* / NOT(Manager) / <Employee>
// Match employees that are NOT under a Manager in the hierarchy
PatternNFA nfa = PatternNFA.compile(List.of(
    PatternStep.type(Department.class).star(),
    PatternStep.not(PatternStep.type(Manager.class)),
    PatternStep.select(Employee.class)
));
```

**Temporal layering:** "A not-followed-by B within 5s" becomes a
negation with a temporal constraint on the assertion. The
`AssertionTransition` can carry a temporal predicate alongside the
sub-NFA — the temporal constraint filters which children are
considered during the assertion check.

## GraphPatternEngine Changes

### TraversalFrame Gains MatchContext

```java
// Before
private record TraversalFrame(Object node, Set<NFAState> activeStates, int depth) {}

// After
private record TraversalFrame(Object node, Set<NFAState> activeStates,
                              MatchContext ctx, int depth) {}
```

Each frame carries its own MatchContext. When the NFA splits
(multiple active states from epsilon closure), all branches share
the same MatchContext instance (safe because immutable). When a
transition fires with a binding, the new MatchContext diverges from
that point.

### Advance Returns Context-Bearing State Sets

The `advance()` method changes from returning `Set<NFAState>` to
returning a set of `(NFAState, MatchContext)` pairs, since different
paths may have different bindings.

**State space:** With bindings, the active set can grow: the same
`NFAState` with different `MatchContext` values produces distinct
`ActiveState` entries. For typical patterns (few bindings, shallow
graphs), this is bounded. Pathological patterns with many bindings
at every level could grow the set, but this mirrors the fundamental
cost of nondeterministic matching with state — unavoidable without
giving up expressiveness.

```java
record ActiveState(NFAState state, MatchContext ctx) {}

private Set<ActiveState> advance(Set<ActiveState> states, Object input) {
    Set<ActiveState> next = new HashSet<>();
    for (ActiveState as : states) {
        for (NFAState.Transition t : as.state().transitions()) {
            if (t.guard().test(input, as.ctx())) {
                MatchContext newCtx = as.ctx();
                if (t.bindingName() != null) {
                    newCtx = newCtx.bind(t.bindingName(), input);
                }
                next.add(new ActiveState(t.target(), newCtx));
            }
        }
    }
    return epsilonClosure(next);
}
```

### Finder Changes

`Finder` delegates to `GraphPatternEngine`, which handles MatchContext
internally. The Finder API doesn't change — it still returns matched
objects. If callers need the bindings that led to a match, a future
`Finder.toMatches()` method can return `List<Match<T>>` where
`Match<T>` carries both the value and the MatchContext. This is not
in scope for #709.

## Implementation Scope

### Changes Required

1. **New classes:**
   - `MatchContext` — immutable binding map
   - `PatternGuard` — functional interface replacing Predicate
   - `NegationStep` — new PatternStep variant

2. **Modified classes:**
   - `PatternStep` — add `bindingName()`, `as()`, change
     `Predicate<Object>` to `PatternGuard` in all record variants
   - `NFAState` — Transition gains `bindingName`, add
     `AssertionTransition` for negation
   - `PatternNFA` — `buildNegationFragment()`, pass binding names
     to transitions, all fragments use `PatternGuard`
   - `GraphPatternEngine` — `TraversalFrame` gains `MatchContext`,
     `advance()` returns context-bearing state sets, assertion
     evaluation in `processNext()`
   - `Quantifier` — no changes needed

3. **Test updates:**
   - All existing `PatternNFATest` and `GraphPatternEngineTest` tests
     update to use `PatternGuard.of()` for existing predicates
   - All `PatternStepTest` and `PatternStepLabelTest` tests update

### Not In Scope

- Temporal transition constraints (within, after, coincides)
- Window management (sliding, tumbling)
- Event lifecycle (logical clocks, expiration)
- Stream-based NFA executor (events arriving over time)
- `Finder.toMatches()` returning bindings alongside results
- MVEL expression syntax for bindings or negation

## Test Plan

### TCK Tests (MVELCompilerTest or new CorrelationPatternTest)

Themed examples — employee hierarchy with correlation and negation:

**Variable binding and correlation:**
- Bind a department, select employees in that department by name
  correlation: `Department.as("dept") / <Employee>[dept.name == "Engineering"]`
- Bind across multiple levels: `Department.as("d") / Team.as("t") / <Employee>[salary > threshold(d, t)]`
- Multiple bindings in one pattern — later steps reference earlier
  bindings
- Binding overwrites: same name bound at different depths, latest wins
- Guard with no bindings — `PatternGuard.of(predicate)` adapter works
  identically to old Predicate<Object>

**Negation:**
- Simple negation: `Department* / NOT(Manager) / <Employee>` —
  employees not under a Manager
- Negation with predicate: `NOT(Employee[salary > 100000])` — no
  highly-paid employees on this path
- Negation at root: `NOT(Department) / <Employee>` — employees not
  directly under a Department
- Negation passes when no children match the negated pattern
- Negation fails (path dies) when a child matches the negated pattern
- Negation with correlation: `Department.as("d") / NOT(Team[name == d.name]) / <Employee>`

**MatchContext:**
- `MatchContext.EMPTY` has no bindings
- `bind()` returns new instance, original unchanged
- `get()` returns null for missing name
- Multiple binds accumulate
- Same name bind overwrites

### Unit Tests

- `PatternGuard.of(Predicate)` adapter passes input, ignores context
- `PatternGuard.ALWAYS_TRUE` always returns true
- `PatternStep.type(X).as("name")` sets bindingName
- `PatternStep.type(X).as("a").star()` preserves bindingName through
  quantifier methods
- `NegationStep` created via `PatternStep.not(steps)`
- NFA compilation with negation produces assertion transitions
- NFA compilation preserves binding names on transitions
- Existing tests pass with PatternGuard migration (no behavioral change)

## References

- mvel/mvel#709 — unify graph/temporal pattern algebra
- mvel/mvel#701 — OOPath recursive descent
- mvel/mvel#707 — OOPath over generic graph API
- PatternStep.java — sealed interface, all record variants
- PatternNFA.java — Thompson's construction compiler
- NFAState.java — NFA state with transitions
- GraphPatternEngine.java — NFA-driven graph traversal
- Finder.java — traversal result wrapper
- Quantifier.java — quantifier sealed interface
