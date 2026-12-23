# Unify Graph & Temporal Patterns Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-709-unify-graph-temporal-patterns/2026-12-23-unify-graph-temporal-patterns-design.md`
**Focal issue:** #709 — unify spatial graph patterns and temporal CEP patterns via shared NFA algebra
**Issue group:** #709

**Goal:** Extend the OOPath pattern algebra with MatchContext (variable binding/correlation), PatternGuard (context-aware guards), and NegationStep (zero-width assert-not) — the non-temporal constructs that CEP requires.

**Architecture:** Introduce an immutable `MatchContext` that travels with each NFA path, replace `Predicate<Object>` guards with `PatternGuard` that receives both input and context, add `.as(name)` binding on `PatternStep`, and add `NegationStep` with assertion transitions on `NFAState`. The GraphPatternEngine tracks `ActiveState(NFAState, MatchContext)` pairs instead of bare states.

**Tech Stack:** Java 17, JUnit 5, AssertJ

## Global Constraints

- All changes in `org.mvel3.oopath` package (mvel3-core module)
- All existing tests must pass after migration (no behavioral change)
- PatternStep is a sealed interface — new variants require `permits` update
- Use `PatternGuard.of(predicate)` adapter for migrating existing `Predicate<Object>` usage
- Use `PatternGuard.ALWAYS_TRUE` instead of `PatternStep.ALWAYS_TRUE`

---

## Batch 1: Foundation — MatchContext, PatternGuard, API migration

After this batch: all existing tests pass with the new guard/binding API. No new functionality yet — just the foundation.

### Task 1: Create MatchContext and PatternGuard

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/oopath/MatchContext.java`
- Create: `mvel3-core/src/main/java/org/mvel3/oopath/PatternGuard.java`
- Test: `mvel3-core/src/test/java/org/mvel3/oopath/MatchContextTest.java`

**Interfaces:**
- Produces: `MatchContext` — `EMPTY`, `bind(String, Object)`, `get(String)`, `get(String, Class<T>)`, `has(String)`, `bindings()`
- Produces: `PatternGuard` — `test(Object, MatchContext)`, `of(Predicate<Object>)`, `ALWAYS_TRUE`

- [ ] **Step 1: Write MatchContext unit tests**

```java
package org.mvel3.oopath;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class MatchContextTest {

    @Test
    void emptyContextHasNoBindings() {
        assertThat(MatchContext.EMPTY.bindings()).isEmpty();
    }

    @Test
    void bindCreatesNewInstance() {
        MatchContext ctx = MatchContext.EMPTY.bind("x", 42);
        assertThat(ctx.get("x")).isEqualTo(42);
        assertThat(MatchContext.EMPTY.has("x")).isFalse();
    }

    @Test
    void typedGetCastsValue() {
        MatchContext ctx = MatchContext.EMPTY.bind("name", "Alice");
        assertThat(ctx.get("name", String.class)).isEqualTo("Alice");
    }

    @Test
    void getMissingReturnsNull() {
        assertThat(MatchContext.EMPTY.get("missing")).isNull();
    }

    @Test
    void multipleBindsAccumulate() {
        MatchContext ctx = MatchContext.EMPTY
                .bind("a", 1)
                .bind("b", 2);
        assertThat(ctx.has("a")).isTrue();
        assertThat(ctx.has("b")).isTrue();
        assertThat(ctx.get("a")).isEqualTo(1);
        assertThat(ctx.get("b")).isEqualTo(2);
    }

    @Test
    void sameNameOverwrites() {
        MatchContext ctx = MatchContext.EMPTY
                .bind("x", "first")
                .bind("x", "second");
        assertThat(ctx.get("x")).isEqualTo("second");
    }

    @Test
    void bindingsMapIsUnmodifiable() {
        MatchContext ctx = MatchContext.EMPTY.bind("k", "v");
        org.junit.jupiter.api.Assertions.assertThrows(
                UnsupportedOperationException.class,
                () -> ctx.bindings().put("new", "val")
        );
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=MatchContextTest -pl mvel3-core`
Expected: compilation error — `MatchContext` does not exist

- [ ] **Step 3: Implement MatchContext**

```java
package org.mvel3.oopath;

import java.util.LinkedHashMap;
import java.util.Map;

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

- [ ] **Step 4: Implement PatternGuard**

```java
package org.mvel3.oopath;

import java.util.function.Predicate;

@FunctionalInterface
public interface PatternGuard {

    boolean test(Object input, MatchContext ctx);

    static PatternGuard of(Predicate<Object> predicate) {
        return (input, ctx) -> predicate.test(input);
    }

    PatternGuard ALWAYS_TRUE = (input, ctx) -> true;
}
```

- [ ] **Step 5: Run MatchContext tests to verify they pass**

Run: `mvn test -Dtest=MatchContextTest -pl mvel3-core`
Expected: all PASS

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/oopath/MatchContext.java \
       mvel3-core/src/main/java/org/mvel3/oopath/PatternGuard.java \
       mvel3-core/src/test/java/org/mvel3/oopath/MatchContextTest.java
git commit -m "feat(oopath): add MatchContext and PatternGuard

Immutable copy-on-write MatchContext carries named bindings through
NFA traversal. PatternGuard replaces Predicate<Object> with context-
aware guards.

Refs #709"
```

### Task 2: Migrate PatternStep to PatternGuard and add binding

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/PatternStep.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/oopath/PatternStepTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/oopath/PatternStepLabelTest.java`

**Interfaces:**
- Consumes: `PatternGuard` from Task 1
- Produces: Updated `PatternStep` with `PatternGuard guard()`, `String bindingName()`, `PatternStep as(String)`, `PatternStep where(PatternGuard)`, `PatternStep where(Predicate<Object>)`

- [ ] **Step 1: Migrate PatternStep interface and all record variants**

Replace the entire `PatternStep.java`. Key changes:
- `Predicate<Object> predicate()` → `PatternGuard guard()`
- Add `String bindingName()` (nullable)
- Add `PatternStep as(String name)`
- Add `PatternStep where(Predicate<Object> predicate)` convenience overload
- Remove `static final Predicate<Object> ALWAYS_TRUE` (now on PatternGuard)
- Each record gains `String bindingName` field
- Factory methods use `PatternGuard.ALWAYS_TRUE` and `null` for bindingName

Full replacement for PatternStep.java — the sealed interface with all 6 record variants (TypeStep, PropertyStep, WildcardStep, SelectionStep, GroupStep). Each record:
- Replaces `Predicate<Object> predicate` field with `PatternGuard guard`
- Adds `String bindingName` field
- All fluent methods (star, plus, optional, times, range) preserve bindingName
- `where(PatternGuard)` replaces the guard
- `where(Predicate<Object>)` calls `PatternGuard.of()`
- `as(String)` returns copy with bindingName set

- [ ] **Step 2: Update PatternStepTest for new API**

Key change: `predicateOnStep` test changes from `step.predicate().test(...)` to `step.guard().test(input, MatchContext.EMPTY)`.

Add new test for `.as()`:
```java
@Test
void bindingNameSetByAs() {
    var step = PatternStep.type(Department.class).as("dept");
    assertThat(step.bindingName()).isEqualTo("dept");
}

@Test
void bindingNamePreservedByQuantifier() {
    var step = PatternStep.type(Department.class).as("dept").star();
    assertThat(step.bindingName()).isEqualTo("dept");
}

@Test
void bindingNameNullByDefault() {
    var step = PatternStep.type(Department.class);
    assertThat(step.bindingName()).isNull();
}

@Test
void whereWithPredicateConvenience() {
    var step = PatternStep.select(Employee.class)
            .where(o -> ((Employee) o).salary() > 50000);
    assertThat(step.guard().test(new Employee("Alice", 80000), MatchContext.EMPTY)).isTrue();
    assertThat(step.guard().test(new Employee("Bob", 30000), MatchContext.EMPTY)).isFalse();
}
```

- [ ] **Step 3: Update PatternStepLabelTest**

Change `o -> true` in `labelBasedSelectionStepQuantifiers` to work with new API (this test passes a `Predicate<Object>` to `where()`).

- [ ] **Step 4: Run PatternStep tests**

Run: `mvn test -Dtest=PatternStepTest,PatternStepLabelTest -pl mvel3-core`
Expected: all PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/oopath/PatternStep.java \
       mvel3-core/src/test/java/org/mvel3/oopath/PatternStepTest.java \
       mvel3-core/src/test/java/org/mvel3/oopath/PatternStepLabelTest.java
git commit -m "feat(oopath): migrate PatternStep to PatternGuard with binding

Replace Predicate<Object> with PatternGuard across all PatternStep
variants. Add .as(name) for variable binding. Add where(Predicate)
convenience overload.

Refs #709"
```

### Task 3: Migrate NFAState + PatternNFA to PatternGuard

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/NFAState.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/PatternNFA.java`
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/GraphPatternEngine.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/oopath/PatternNFATest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/oopath/GraphPatternEngineTest.java`
- Modify: `mvel3-core/src/test/java/org/mvel3/oopath/FinderTest.java`

**Interfaces:**
- Consumes: `PatternGuard`, `MatchContext` from Task 1; updated `PatternStep` from Task 2
- Produces: `NFAState.Transition(PatternGuard guard, String bindingName, NFAState target)`, updated `PatternNFA.compile()` using PatternGuard, `GraphPatternEngine` with PatternGuard-aware transitions

- [ ] **Step 1: Migrate NFAState.Transition**

Change `Transition` record:
```java
// Before
public record Transition(Predicate<Object> guard, NFAState target) {}

// After
public record Transition(PatternGuard guard, String bindingName, NFAState target) {}
```

Update `addTransition`:
```java
public void addTransition(PatternGuard guard, NFAState target) {
    transitions.add(new Transition(guard, null, target));
}

public void addTransition(PatternGuard guard, String bindingName, NFAState target) {
    transitions.add(new Transition(guard, bindingName, target));
}
```

Change `selectionPredicate` field from `Predicate<Object>` to `PatternGuard`:
```java
private PatternGuard selectionGuard;
public void setSelectionGuard(PatternGuard guard) { this.selectionGuard = guard; }
public PatternGuard selectionGuard() { return selectionGuard; }
```

- [ ] **Step 2: Migrate PatternNFA to use PatternGuard**

Update all `buildFragment` and `buildTypeFragment` etc. methods:
- Local `guard` variables change from `Predicate<Object>` to `PatternGuard`
- Guards that test `step.type().isInstance(o)` become `(input, ctx) -> step.type().isInstance(input) && step.guard().test(input, ctx)`
- Guards that test `step.predicate()` become `step.guard()`
- Pass `step.bindingName()` to `addTransition(guard, bindingName, accept)`
- `accept.setSelectionPredicate(step.predicate())` → `accept.setSelectionGuard(step.guard())`

- [ ] **Step 3: Update GraphPatternEngine for PatternGuard**

Change `advance()` to call `t.guard().test(input, MatchContext.EMPTY)` instead of `t.guard().test(input)`. Note: MatchContext threading comes in Batch 2 — for now pass `MatchContext.EMPTY` to maintain existing behavior.

- [ ] **Step 4: Update PatternNFATest**

The test has its own `advance()` helper that calls `t.guard().test(input)`. Update to `t.guard().test(input, MatchContext.EMPTY)`.

- [ ] **Step 5: Update GraphPatternEngineTest and FinderTest**

These tests use `where(o -> ...)` on PatternStep. Since Task 2 added the `where(Predicate<Object>)` convenience overload, these tests should compile without changes. Verify.

- [ ] **Step 6: Run all oopath tests**

Run: `mvn test -Dtest="org.mvel3.oopath.*" -pl mvel3-core`
Expected: all PASS — no behavioral changes, only type migration

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/oopath/NFAState.java \
       mvel3-core/src/main/java/org/mvel3/oopath/PatternNFA.java \
       mvel3-core/src/main/java/org/mvel3/oopath/GraphPatternEngine.java \
       mvel3-core/src/test/java/org/mvel3/oopath/PatternNFATest.java \
       mvel3-core/src/test/java/org/mvel3/oopath/GraphPatternEngineTest.java \
       mvel3-core/src/test/java/org/mvel3/oopath/FinderTest.java
git commit -m "feat(oopath): migrate NFAState/PatternNFA/GraphPatternEngine to PatternGuard

Complete the Predicate<Object> → PatternGuard migration across the
NFA compilation and execution pipeline. All existing tests pass with
identical behavior.

Refs #709"
```

## Batch 2: Variable Binding and Correlation

After this batch: GraphPatternEngine threads MatchContext through NFA traversal, bindings accumulate, and correlation guards work end-to-end.

### Task 4: Thread MatchContext through GraphPatternEngine

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/GraphPatternEngine.java`
- Test: `mvel3-core/src/test/java/org/mvel3/oopath/BindingPatternTest.java`

**Interfaces:**
- Consumes: `MatchContext`, `PatternGuard`, `NFAState.Transition.bindingName()` from Batch 1
- Produces: `GraphPatternEngine` that accumulates bindings and passes `MatchContext` to guards

- [ ] **Step 1: Write failing binding test**

```java
package org.mvel3.oopath;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class BindingPatternTest {

    record Company(String name, List<Department> departments) {}
    record Department(String name, int budget, List<Employee> staff) {}
    record Employee(String name, int salary, String dept) {}

    private Company sampleCompany() {
        return new Company("Acme", List.of(
                new Department("Engineering", 500000, List.of(
                        new Employee("Alice", 90000, "Engineering"),
                        new Employee("Bob", 60000, "Engineering")
                )),
                new Department("Sales", 200000, List.of(
                        new Employee("Carol", 70000, "Sales"),
                        new Employee("Dave", 50000, "Sales")
                ))
        ));
    }

    @Test
    void bindDepartmentCorrelateInEmployeeGuard() {
        // Bind the department, then select employees whose dept field matches
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class).as("dept"),
                PatternStep.select(Employee.class).where((input, ctx) -> {
                    Department dept = ctx.get("dept", Department.class);
                    Employee emp = (Employee) input;
                    return emp.dept().equals(dept.name()) && emp.salary() > 65000;
                })
        ));
        var engine = new GraphPatternEngine<>(nfa, Employee.class);
        var results = new ArrayList<Employee>();
        engine.match(sampleCompany()).forEachRemaining(results::add);

        assertThat(results).extracting(Employee::name)
                .containsExactly("Alice", "Carol");
    }

    @Test
    void bindingNotAvailableBeforeStep() {
        // Guard referencing a binding that hasn't been bound yet — ctx returns null
        var nfa = PatternNFA.compile(List.of(
                PatternStep.select(Employee.class).where((input, ctx) -> {
                    return ctx.get("dept") == null;
                })
        ));
        var engine = new GraphPatternEngine<>(nfa, Employee.class);
        var results = new ArrayList<Employee>();
        engine.match(sampleCompany()).forEachRemaining(results::add);

        assertThat(results).hasSize(4);
    }

    @Test
    void multipleBindingsAccumulate() {
        record Org(String name, List<Region> regions) {}
        record Region(String name, List<Office> offices) {}
        record Office(String name, String regionName) {}

        var org = new Org("Global", List.of(
                new Region("East", List.of(
                        new Office("NYC", "East"),
                        new Office("Boston", "East")
                )),
                new Region("West", List.of(
                        new Office("LA", "West")
                ))
        ));

        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Region.class).as("r"),
                PatternStep.select(Office.class).where((input, ctx) -> {
                    Region r = ctx.get("r", Region.class);
                    Office o = (Office) input;
                    return o.regionName().equals(r.name());
                })
        ));
        var engine = new GraphPatternEngine<>(nfa, Office.class);
        var results = new ArrayList<Office>();
        engine.match(org).forEachRemaining(results::add);

        assertThat(results).extracting(Office::name)
                .containsExactly("NYC", "Boston", "LA");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=BindingPatternTest -pl mvel3-core`
Expected: FAIL — bindings not threaded, `ctx.get("dept")` returns null during correlation

- [ ] **Step 3: Implement ActiveState and MatchContext threading in GraphPatternEngine**

Key changes to `GraphPatternEngine`:

1. Add `ActiveState` record:
```java
record ActiveState(NFAState state, MatchContext ctx) {}
```

2. Change `TraversalFrame`:
```java
private record TraversalFrame(Object node, Set<ActiveState> activeStates, int depth) {}
```

3. Update `epsilonClosure` to work with `Set<ActiveState>`:
```java
private Set<ActiveState> epsilonClosure(Set<ActiveState> states) {
    Set<ActiveState> closure = new HashSet<>(states);
    Queue<ActiveState> queue = new LinkedList<>(states);
    while (!queue.isEmpty()) {
        ActiveState current = queue.poll();
        for (NFAState eps : current.state().epsilonTransitions()) {
            ActiveState next = new ActiveState(eps, current.ctx());
            if (closure.add(next)) {
                queue.add(next);
            }
        }
    }
    return closure;
}
```

4. Update `advance` to thread MatchContext and handle bindings:
```java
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

5. Update `MatchIterator` to use `Set<ActiveState>`:
- Constructor creates `ActiveState(startState, MatchContext.EMPTY)` for initial set
- `processNext` works with `Set<ActiveState>` throughout
- Accept check: `state.isAccept() && selectType.isInstance(node)`

6. `ActiveState` needs proper `equals`/`hashCode`. Since it's a record, equals compares both fields. `MatchContext` needs `equals`/`hashCode` based on its `bindings` map — add these to `MatchContext`.

- [ ] **Step 4: Add equals/hashCode to MatchContext**

```java
@Override
public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof MatchContext mc)) return false;
    return bindings.equals(mc.bindings);
}

@Override
public int hashCode() {
    return bindings.hashCode();
}
```

- [ ] **Step 5: Run all tests**

Run: `mvn test -Dtest="org.mvel3.oopath.*" -pl mvel3-core`
Expected: all PASS — existing tests unchanged, new binding tests pass

- [ ] **Step 6: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/oopath/GraphPatternEngine.java \
       mvel3-core/src/main/java/org/mvel3/oopath/MatchContext.java \
       mvel3-core/src/test/java/org/mvel3/oopath/BindingPatternTest.java
git commit -m "feat(oopath): thread MatchContext through NFA traversal

GraphPatternEngine now tracks ActiveState(NFAState, MatchContext)
pairs. Bindings accumulate via .as() and are available to PatternGuard
correlation predicates.

Refs #709"
```

## Batch 3: Negation

After this batch: NegationStep works as a zero-width assert-not, checking children of the current node against a sub-NFA.

### Task 5: NegationStep + AssertionTransition + NFA construction + tests

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/PatternStep.java` (add NegationStep)
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/NFAState.java` (add AssertionTransition)
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/PatternNFA.java` (add buildNegationFragment)
- Modify: `mvel3-core/src/main/java/org/mvel3/oopath/GraphPatternEngine.java` (assertion evaluation)
- Test: `mvel3-core/src/test/java/org/mvel3/oopath/NegationPatternTest.java`

**Interfaces:**
- Consumes: `PatternGuard`, `MatchContext`, `ActiveState` from Batches 1-2
- Produces: `NegationStep`, `NFAState.AssertionTransition`, `PatternStep.not()` factory methods, assertion evaluation in `GraphPatternEngine`

- [ ] **Step 1: Write failing negation tests**

```java
package org.mvel3.oopath;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NegationPatternTest {

    record Hospital(String name, List<Department> departments) {}
    record Department(String name, List<Object> staff) {}
    record Manager(String name, int salary) {}
    record Doctor(String name, int salary) {}
    record Nurse(String name, int salary) {}

    private Hospital sampleHospital() {
        return new Hospital("General", List.of(
                new Department("Cardiology", List.of(
                        new Manager("Dr. Boss", 200000),
                        new Doctor("Dr. Heart", 150000)
                )),
                new Department("Radiology", List.of(
                        new Doctor("Dr. Scan", 120000),
                        new Nurse("Nurse Ray", 80000)
                ))
        ));
    }

    @Test
    void negationBlocksPathWhenChildMatches() {
        // Find doctors in departments that do NOT contain a Manager
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class),
                PatternStep.not(PatternStep.type(Manager.class)),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        // Cardiology has a Manager → blocked; Radiology has no Manager → Dr. Scan found
        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Scan");
    }

    @Test
    void negationPassesWhenNoChildMatches() {
        // Find doctors in departments that do NOT contain a Nurse
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class),
                PatternStep.not(PatternStep.type(Nurse.class)),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        // Cardiology has no Nurse → Dr. Heart found; Radiology has Nurse → blocked
        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Heart");
    }

    @Test
    void negationWithPredicate() {
        // NOT(Doctor with salary > 140000) — block if any highly-paid doctor exists
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class),
                PatternStep.not(PatternStep.type(Doctor.class)
                        .where(o -> ((Doctor) o).salary() > 140000)),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        // Cardiology: Dr. Heart salary 150000 > 140000 → blocked
        // Radiology: Dr. Scan salary 120000 ≤ 140000 → passes, Dr. Scan found
        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Scan");
    }

    @Test
    void negationWithCorrelation() {
        // Bind department, then negate based on correlation
        // NOT(Doctor whose name starts with same letter as department name)
        var nfa = PatternNFA.compile(List.of(
                PatternStep.type(Department.class).as("dept"),
                PatternStep.not(PatternStep.type(Doctor.class)
                        .where((input, ctx) -> {
                            Department dept = ctx.get("dept", Department.class);
                            Doctor doc = (Doctor) input;
                            return doc.name().startsWith(dept.name().substring(0, 1));
                        })),
                PatternStep.select(Doctor.class)
        ));
        var engine = new GraphPatternEngine<>(nfa, Doctor.class);
        var results = new ArrayList<Doctor>();
        engine.match(sampleHospital()).forEachRemaining(results::add);

        // Cardiology: no Doctor name starts with "C" → negation passes → Dr. Heart found
        // Radiology: no Doctor name starts with "R" → negation passes → Dr. Scan found
        assertThat(results).extracting(Doctor::name)
                .containsExactly("Dr. Heart", "Dr. Scan");
    }

    @Test
    void negationStepRejectsQuantifiers() {
        var step = PatternStep.not(PatternStep.type(Manager.class));
        assertThatThrownBy(step::star)
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(step::plus)
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> step.times(2))
                .isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> step.range(1, 3))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void negationStepFactoryMethods() {
        var step = PatternStep.not(
                PatternStep.type(Manager.class),
                PatternStep.type(Nurse.class)
        );
        assertThat(step).isInstanceOf(PatternStep.NegationStep.class);
        assertThat(step.quantifier()).isEqualTo(Quantifier.ONCE);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -Dtest=NegationPatternTest -pl mvel3-core`
Expected: compilation error — `NegationStep` does not exist

- [ ] **Step 3: Add NegationStep to PatternStep sealed interface**

Add to `PatternStep.java`:

```java
record NegationStep(List<PatternStep> negated, Quantifier quantifier,
                    PatternGuard guard, String bindingName) implements PatternStep {
    @Override
    public PatternStep star() { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }
    @Override
    public PatternStep plus() { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }
    @Override
    public PatternStep optional() { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }
    @Override
    public PatternStep times(int n) { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }
    @Override
    public PatternStep range(int min, int max) { throw new UnsupportedOperationException("Quantifiers not supported on NegationStep"); }
    @Override
    public PatternStep where(PatternGuard guard) { return new NegationStep(negated, quantifier, guard, bindingName); }
    @Override
    public PatternStep where(Predicate<Object> predicate) { return where(PatternGuard.of(predicate)); }
    @Override
    public PatternStep as(String name) { return new NegationStep(negated, quantifier, guard, name); }
}

static NegationStep not(PatternStep... steps) {
    return new NegationStep(List.of(steps), Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
}

static NegationStep not(List<PatternStep> steps) {
    return new NegationStep(steps, Quantifier.ONCE, PatternGuard.ALWAYS_TRUE, null);
}
```

Update the `permits` clause on the sealed interface to include `NegationStep`.

- [ ] **Step 4: Add AssertionTransition to NFAState**

Add to `NFAState.java`:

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

Also update `deepCopyState` in `PatternNFA` to copy assertion transitions.

- [ ] **Step 5: Add buildNegationFragment to PatternNFA**

Add to both `buildFragment` switch chains:

```java
} else if (step instanceof PatternStep.NegationStep ns) {
    return buildNegationFragment(ns);
}
```

And for the MetaModel/accessor overload:
```java
} else if (step instanceof PatternStep.NegationStep ns) {
    return buildNegationFragment(ns, metaModel, accessor);
}
```

Implement `buildNegationFragment`:

```java
private static Fragment buildNegationFragment(PatternStep.NegationStep step) {
    PatternNFA subNfa = PatternNFA.compile(step.negated());
    NFAState start = new NFAState();
    NFAState accept = new NFAState();
    start.addAssertion(subNfa, true, accept);
    return new Fragment(start, accept);
}

private static Fragment buildNegationFragment(PatternStep.NegationStep step,
                                               MetaModel metaModel,
                                               DataAccessor accessor) {
    PatternNFA subNfa = PatternNFA.compile(step.negated(), metaModel, accessor);
    NFAState start = new NFAState();
    NFAState accept = new NFAState();
    start.addAssertion(subNfa, true, accept);
    return new Fragment(start, accept);
}
```

- [ ] **Step 6: Add assertion evaluation to GraphPatternEngine**

In the `advance()` method, after processing regular transitions, add assertion handling:

```java
for (ActiveState as : states) {
    for (NFAState.AssertionTransition a : as.state().assertions()) {
        boolean subMatches = runSubNfa(a.subNfa(), input, as.ctx());
        if (a.negated() && !subMatches) {
            next.add(new ActiveState(a.onPass(), as.ctx()));
        } else if (!a.negated() && subMatches) {
            next.add(new ActiveState(a.onPass(), as.ctx()));
        }
    }
}
```

Add the `runSubNfa` helper:

```java
private boolean runSubNfa(PatternNFA subNfa, Object parentNode, MatchContext ctx) {
    List<Object> children = getChildren(parentNode);
    for (Object child : children) {
        Set<ActiveState> subStates = epsilonClosure(
                Set.of(new ActiveState(subNfa.startState(), ctx)));
        Set<ActiveState> advanced = advance(subStates, child);
        if (advanced.stream().anyMatch(as -> as.state().isAccept())) {
            return true;
        }
    }
    return false;
}
```

Note: `runSubNfa` checks immediate children only (one level deep). The negated sub-NFA matches against individual children, not full sub-trees. This is correct for "none of the children match the pattern."

- [ ] **Step 7: Run all oopath tests**

Run: `mvn test -Dtest="org.mvel3.oopath.*" -pl mvel3-core`
Expected: all PASS — existing tests unchanged, new negation tests pass

- [ ] **Step 8: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/oopath/PatternStep.java \
       mvel3-core/src/main/java/org/mvel3/oopath/NFAState.java \
       mvel3-core/src/main/java/org/mvel3/oopath/PatternNFA.java \
       mvel3-core/src/main/java/org/mvel3/oopath/GraphPatternEngine.java \
       mvel3-core/src/test/java/org/mvel3/oopath/NegationPatternTest.java
git commit -m "feat(oopath): add NegationStep with assertion transitions

Zero-width assert-not via AssertionTransition on NFAState. NegationStep
checks children of the current node against a sub-NFA — if any child
matches, the main NFA path dies.

Refs #709"
```

## References

- `docs/specs/issue-709-unify-graph-temporal-patterns/2026-12-23-unify-graph-temporal-patterns-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/oopath/PatternStep.java` — sealed interface, all record variants
- `mvel3-core/src/main/java/org/mvel3/oopath/PatternNFA.java:36-78` — compile methods
- `mvel3-core/src/main/java/org/mvel3/oopath/NFAState.java:30-33` — Transition record
- `mvel3-core/src/main/java/org/mvel3/oopath/GraphPatternEngine.java:55-184` — match engine
- `mvel3-core/src/main/java/org/mvel3/oopath/Finder.java` — traversal result wrapper
- `mvel3-core/src/test/java/org/mvel3/oopath/PatternNFATest.java` — NFA unit tests
- `mvel3-core/src/test/java/org/mvel3/oopath/GraphPatternEngineTest.java` — engine tests
- `mvel3-core/src/test/java/org/mvel3/oopath/PatternStepTest.java` — step API tests
- GitHub #709 — unify graph/temporal pattern algebra
- GitHub #701 — OOPath recursive descent
- GitHub #707 — OOPath over generic graph API
