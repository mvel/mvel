# TupleTypeRegistry Lazy Reification Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** `docs/specs/issue-628-tuple-type-registry-lazy/2026-12-12-tuple-type-registry-design.md`
**Focal issue:** #628 — tuple-type-registry-lazy-reification
**Issue group:** #628

**Goal:** Add a `TupleTypeRegistry` that interns signature keys and lazily
reifies concrete tuple/collection classes, with parity between compiled
and interpreted modes.

**Architecture:** Interned signature keys provide O(1) type identity via
pointer comparison (`==`). Two construction paths (literal for compiled,
programmatic for interpreted) converge to the same interned string.
Reifiable collection subclasses extend JDK types with one pointer
overhead. The registry lazily generates concrete classes via
KieMemoryCompiler only when explicitly requested.

**Tech Stack:** Java 17, JUnit 5, AssertJ, KieMemoryCompiler, ClassManager

## Global Constraints

- Tuples remain records — no mutable fields, no wrapper objects
- Signature key field stays `String` — just a pointer
- Zero allocation overhead beyond the existing `signatureKey` field
- Thread-safe registry (ConcurrentHashMap)
- All collection subclasses must pass `instanceof` for their JDK parent

---

## Batch 1: TupleTypeRegistry — signature interning and lazy reification

### Task 1: TupleTypeRegistry with signature interning

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/TupleTypeRegistry.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/TupleTypeRegistryTest.java`

**Interfaces:**
- Produces: `TupleTypeRegistry.intern(Class<?>... componentTypes)` → `String` (interned),
  `TupleTypeRegistry.intern(String signatureKey)` → `String` (interned),
  `TupleTypeRegistry.reify(String signatureKey, ClassManager classManager)` → `Class<?>`

- [ ] **Step 1: Write failing tests for signature interning**

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class TupleTypeRegistryTest {

    @Test
    void internFromClasses() {
        String key = TupleTypeRegistry.intern(String.class, Integer.class);
        assertThat(key).isEqualTo("(String, Integer)");
    }

    @Test
    void internedKeysAreIdentical() {
        String key1 = TupleTypeRegistry.intern(String.class, Integer.class);
        String key2 = TupleTypeRegistry.intern(String.class, Integer.class);
        assertThat(key1).isSameAs(key2);
    }

    @Test
    void internFromString() {
        String key = TupleTypeRegistry.intern("(String, Integer)");
        assertThat(key).isEqualTo("(String, Integer)");
    }

    @Test
    void literalAndProgrammaticConverge() {
        String literal = TupleTypeRegistry.intern("(String, Integer)");
        String programmatic = TupleTypeRegistry.intern(String.class, Integer.class);
        assertThat(literal).isSameAs(programmatic);
    }

    @Test
    void differentTypesProduceDifferentKeys() {
        String key1 = TupleTypeRegistry.intern(String.class, Integer.class);
        String key2 = TupleTypeRegistry.intern(Integer.class, String.class);
        assertThat(key1).isNotSameAs(key2);
    }

    @Test
    void internThreeComponents() {
        String key = TupleTypeRegistry.intern(String.class, Integer.class, Boolean.class);
        assertThat(key).isEqualTo("(String, Integer, Boolean)");
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=TupleTypeRegistryTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: Compilation failure — `TupleTypeRegistry` does not exist

- [ ] **Step 3: Implement TupleTypeRegistry**

```java
package org.mvel3.units;

import org.mvel3.ClassManager;
import org.mvel3.javacompiler.KieMemoryCompiler;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TupleTypeRegistry {

    private static final ConcurrentHashMap<String, Class<?>> reifiedClasses = new ConcurrentHashMap<>();

    private TupleTypeRegistry() {}

    public static String intern(Class<?>... componentTypes) {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < componentTypes.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(componentTypes[i].getSimpleName());
        }
        sb.append(")");
        return sb.toString().intern();
    }

    public static String intern(String signatureKey) {
        return signatureKey.intern();
    }

    public static Class<?> reify(String signatureKey, ClassManager classManager) {
        return reifiedClasses.computeIfAbsent(signatureKey, key -> {
            String[] typeNames = parseComponentTypes(key);
            int arity = typeNames.length;
            String className = "ReifiedTuple_" + String.join("_", typeNames);
            String fqcn = "org.mvel3.units.reified." + className;

            StringBuilder src = new StringBuilder();
            src.append("package org.mvel3.units.reified;\n");
            src.append("import org.mvel3.units.Tuple").append(arity).append(";\n");
            src.append("public class ").append(className);
            src.append(" extends Tuple").append(arity).append(" {\n");
            src.append("  public ").append(className).append("(");
            for (int i = 0; i < arity; i++) {
                if (i > 0) src.append(", ");
                src.append("Object component").append(i + 1);
            }
            src.append(") {\n");
            src.append("    super(");
            for (int i = 0; i < arity; i++) {
                if (i > 0) src.append(", ");
                src.append("component").append(i + 1);
            }
            src.append(", \"").append(key).append("\");\n");
            src.append("  }\n");
            src.append("}\n");

            KieMemoryCompiler.compile(classManager, Map.of(fqcn, src.toString()),
                    TupleTypeRegistry.class.getClassLoader());
            return classManager.getClass(fqcn);
        });
    }

    static String[] parseComponentTypes(String signatureKey) {
        String inner = signatureKey.substring(1, signatureKey.length() - 1);
        String[] parts = inner.split(",");
        for (int i = 0; i < parts.length; i++) {
            parts[i] = parts[i].trim();
        }
        return parts;
    }
}
```

Note: `Tuple2` etc. are records and cannot be extended with `extends`.
The reified class will need to be a standalone class that implements
`Tuple` directly instead. Adjust at implementation time — the records
provide `component()` and `signatureKey()` via the interface. The reified
class is a concrete class implementing `Tuple` that bakes in the
signature key. Update the `Tuple` sealed interface to add a
`permits` clause for the reified class (via a non-sealed intermediate
or by making the reified class implement a non-sealed sub-interface).

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=TupleTypeRegistryTest`
Expected: All 6 tests PASS

- [ ] **Step 5: Add reification test**

```java
@Test
void reifyProducesClass() {
    ClassManager cm = new ClassManager();
    String key = TupleTypeRegistry.intern(String.class, Integer.class);
    Class<?> reified = TupleTypeRegistry.reify(key, cm);
    assertThat(reified).isNotNull();
    assertThat(Tuple.class.isAssignableFrom(reified)).isTrue();
}

@Test
void reifySameKeyReturnsSameClass() {
    ClassManager cm = new ClassManager();
    String key = TupleTypeRegistry.intern(String.class, Integer.class);
    Class<?> reified1 = TupleTypeRegistry.reify(key, cm);
    Class<?> reified2 = TupleTypeRegistry.reify(key, cm);
    assertThat(reified1).isSameAs(reified2);
}
```

- [ ] **Step 6: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=TupleTypeRegistryTest`
Expected: All 8 tests PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/TupleTypeRegistry.java
git add mvel3-core/src/test/java/org/mvel3/units/TupleTypeRegistryTest.java
git commit -m "feat(#628): add TupleTypeRegistry with signature interning and lazy reification

Refs #628"
```

---

## Batch 2: Reifiable collection classes

### Task 2: Reifiable collection subclasses

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/units/ReifiableArrayList.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/ReifiableLinkedList.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/ReifiableHashSet.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/ReifiableTreeSet.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/ReifiableHashMap.java`
- Create: `mvel3-core/src/main/java/org/mvel3/units/Reifiable.java`
- Test: `mvel3-core/src/test/java/org/mvel3/units/ReifiableCollectionsTest.java`

**Interfaces:**
- Produces: `Reifiable` interface with `String signatureKey()`,
  `ReifiableArrayList<T>`, `ReifiableLinkedList<T>`,
  `ReifiableHashSet<T>`, `ReifiableTreeSet<T>`,
  `ReifiableHashMap<K,V>` — each extends JDK parent and implements `Reifiable`

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3.units;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;

class ReifiableCollectionsTest {

    @Test
    void reifiableArrayListIsArrayList() {
        ReifiableArrayList<String> list = ReifiableArrayList.of("List<String>", List.of("a", "b"));
        assertThat(list).isInstanceOf(ArrayList.class);
        assertThat(list).containsExactly("a", "b");
        assertThat(list.signatureKey()).isEqualTo("List<String>");
    }

    @Test
    void reifiableLinkedListIsLinkedList() {
        ReifiableLinkedList<String> list = ReifiableLinkedList.of("LinkedList<String>", List.of("a", "b"));
        assertThat(list).isInstanceOf(LinkedList.class);
        assertThat(list).containsExactly("a", "b");
        assertThat(list.signatureKey()).isEqualTo("LinkedList<String>");
    }

    @Test
    void reifiableHashSetIsHashSet() {
        ReifiableHashSet<String> set = ReifiableHashSet.of("Set<String>", List.of("a", "b"));
        assertThat(set).isInstanceOf(HashSet.class);
        assertThat(set).containsExactlyInAnyOrder("a", "b");
        assertThat(set.signatureKey()).isEqualTo("Set<String>");
    }

    @Test
    void reifiableTreeSetIsTreeSet() {
        ReifiableTreeSet<String> set = ReifiableTreeSet.of("TreeSet<String>", List.of("b", "a"));
        assertThat(set).isInstanceOf(TreeSet.class);
        assertThat(set).containsExactly("a", "b");
        assertThat(set.signatureKey()).isEqualTo("TreeSet<String>");
    }

    @Test
    void reifiableHashMapIsHashMap() {
        ReifiableHashMap<String, Integer> map = ReifiableHashMap.of("Map<String, Integer>",
                Map.of("a", 1, "b", 2));
        assertThat(map).isInstanceOf(HashMap.class);
        assertThat(map).containsEntry("a", 1).containsEntry("b", 2);
        assertThat(map.signatureKey()).isEqualTo("Map<String, Integer>");
    }

    @Test
    void allImplementReifiable() {
        assertThat(ReifiableArrayList.of("List<String>", List.of())).isInstanceOf(Reifiable.class);
        assertThat(ReifiableLinkedList.of("LinkedList<String>", List.of())).isInstanceOf(Reifiable.class);
        assertThat(ReifiableHashSet.of("Set<String>", List.of())).isInstanceOf(Reifiable.class);
        assertThat(ReifiableTreeSet.of("TreeSet<String>", List.of())).isInstanceOf(Reifiable.class);
        assertThat(ReifiableHashMap.of("Map<String, Integer>", Map.of())).isInstanceOf(Reifiable.class);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=ReifiableCollectionsTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: Compilation failure — classes don't exist

- [ ] **Step 3: Implement Reifiable interface and all collection subclasses**

`Reifiable.java`:
```java
package org.mvel3.units;

public interface Reifiable {
    String signatureKey();
}
```

`ReifiableArrayList.java`:
```java
package org.mvel3.units;

import java.util.ArrayList;
import java.util.Collection;

public class ReifiableArrayList<T> extends ArrayList<T> implements Reifiable {
    private final String signatureKey;

    public ReifiableArrayList(String signatureKey) {
        this.signatureKey = signatureKey;
    }

    public ReifiableArrayList(String signatureKey, Collection<? extends T> c) {
        super(c);
        this.signatureKey = signatureKey;
    }

    @Override
    public String signatureKey() {
        return signatureKey;
    }

    public static <T> ReifiableArrayList<T> of(String signatureKey, Collection<? extends T> c) {
        return new ReifiableArrayList<>(signatureKey, c);
    }
}
```

Follow the same pattern for `ReifiableLinkedList` (extends `LinkedList`),
`ReifiableHashSet` (extends `HashSet`), `ReifiableTreeSet` (extends `TreeSet`),
`ReifiableHashMap` (extends `HashMap`, factory takes `Map` not `Collection`).

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=ReifiableCollectionsTest`
Expected: All 6 tests PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Reifiable.java
git add mvel3-core/src/main/java/org/mvel3/units/ReifiableArrayList.java
git add mvel3-core/src/main/java/org/mvel3/units/ReifiableLinkedList.java
git add mvel3-core/src/main/java/org/mvel3/units/ReifiableHashSet.java
git add mvel3-core/src/main/java/org/mvel3/units/ReifiableTreeSet.java
git add mvel3-core/src/main/java/org/mvel3/units/ReifiableHashMap.java
git add mvel3-core/src/test/java/org/mvel3/units/ReifiableCollectionsTest.java
git commit -m "feat(#628): add Reifiable interface and collection subclasses

ReifiableArrayList, ReifiableLinkedList, ReifiableHashSet,
ReifiableTreeSet, ReifiableHashMap — each extends JDK parent with
signatureKey field. One pointer overhead per instance.

Refs #628"
```

---

## Batch 3: Transpiler integration — collections emit reifiable types

### Task 3: Transpiler emits reifiable collections and supports concrete target types

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:927-977` (COLLECTION_TYPE_MAP and buildCollectionFromLiteral)
- Test: `mvel3-core/src/test/java/org/mvel3/MVELTranspilerTest.java` (add collection target type tests)
- Test: `mvel3-core/src/test/java/org/mvel3/MVELCompilerTest.java` (add integration tests)

**Interfaces:**
- Consumes: `ReifiableArrayList`, `ReifiableLinkedList`, `ReifiableHashSet`,
  `ReifiableTreeSet`, `ReifiableHashMap` from Task 2
- Produces: transpiled code that creates `Reifiable*` instances with signature keys

- [ ] **Step 1: Write failing transpiler tests**

Add tests to `MVELTranspilerTest` (or create a new `CollectionTargetTypeTranspilerTest`):

```java
@Test
void linkedListTargetType() {
    test("LinkedList<String> x = [\"a\", \"b\"]; x;",
         expectedTranspiledOutput);  // exact output TBD at implementation
}

@Test
void treeSetTargetType() {
    test("TreeSet<String> x = [\"b\", \"a\"]; x;",
         expectedTranspiledOutput);
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=CollectionTargetTypeTranspilerTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: FAIL — `LinkedList` and `TreeSet` not in `COLLECTION_TYPE_MAP`

- [ ] **Step 3: Expand COLLECTION_TYPE_MAP and modify buildCollectionFromLiteral**

In `MVELToJavaRewriter.java`:

1. Add concrete types to `COLLECTION_TYPE_MAP`:
```java
private static final Map<String, String> COLLECTION_TYPE_MAP = Map.ofEntries(
    Map.entry("Set", "org.mvel3.units.ReifiableHashSet"),
    Map.entry("SortedSet", "org.mvel3.units.ReifiableTreeSet"),
    Map.entry("NavigableSet", "org.mvel3.units.ReifiableTreeSet"),
    Map.entry("Queue", "java.util.ArrayDeque"),
    Map.entry("Deque", "java.util.ArrayDeque"),
    Map.entry("Collection", "org.mvel3.units.ReifiableArrayList"),
    Map.entry("Iterable", "org.mvel3.units.ReifiableArrayList"),
    Map.entry("List", "org.mvel3.units.ReifiableArrayList"),
    Map.entry("ArrayList", "org.mvel3.units.ReifiableArrayList"),
    Map.entry("LinkedList", "org.mvel3.units.ReifiableLinkedList"),
    Map.entry("TreeSet", "org.mvel3.units.ReifiableTreeSet"),
    Map.entry("HashSet", "org.mvel3.units.ReifiableHashSet"),
    Map.entry("HashMap", "org.mvel3.units.ReifiableHashMap"),
    Map.entry("Map", "org.mvel3.units.ReifiableHashMap")
);
```

2. Modify `buildCollectionFromLiteral` to pass the signature key as the
   first constructor argument when the impl class is a `Reifiable*` type.
   Build the signature key from the target type's generic parameters:
   e.g., `Set<String>` → `"Set<String>"`.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=CollectionTargetTypeTranspilerTest`
Expected: PASS

- [ ] **Step 5: Write failing integration tests**

Add to `MVELCompilerTest` or new `ReifiableCollectionIntegrationTest`:

```java
@Test
void listLiteralProducesReifiableArrayList() {
    // List<String> x = ["a", "b"]; x;
    // Result should be a ReifiableArrayList with signatureKey
}

@Test
void linkedListLiteralProducesReifiableLinkedList() {
    // LinkedList<String> x = ["a", "b"]; x;
}

@Test
void setLiteralProducesReifiableHashSet() {
    // Set<String> x = ["a", "b"]; x;
}

@Test
void treeSetLiteralProducesReifiableTreeSet() {
    // TreeSet<String> x = ["b", "a"]; x;
    // Result should be sorted
}
```

- [ ] **Step 6: Run integration tests**

Run: `mvn test -pl mvel3-core -Dtest=ReifiableCollectionIntegrationTest`
Expected: PASS

- [ ] **Step 7: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java
git add mvel3-core/src/test/java/org/mvel3/...
git commit -m "feat(#628): transpiler emits reifiable collections with signature keys

Expanded COLLECTION_TYPE_MAP to include concrete types (LinkedList,
TreeSet, HashSet, HashMap). Collection literals with declared target
types produce Reifiable* instances carrying interned signature keys.

Refs #628"
```

---

## Batch 4: Interpreter parity — intern signature keys at tuple/collection creation

### Task 4: Interpreter interns signature keys for tuples and collections

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java`
- Test: `mvel3-core/src/test/java/org/mvel3/interpreter/InterpreterTupleSignatureTest.java` (new)

**Interfaces:**
- Consumes: `TupleTypeRegistry.intern(Class<?>...)` from Task 1,
  `ReifiableArrayList` etc. from Task 2
- Produces: interpreter creates tuples with interned signature keys from
  runtime component types; collection creation uses `Reifiable*` classes

- [ ] **Step 1: Write failing tests for interpreter tuple signature interning**

```java
package org.mvel3.interpreter;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Tuple2;
import org.mvel3.units.TupleTypeRegistry;

import static org.assertj.core.api.Assertions.assertThat;

class InterpreterTupleSignatureTest {

    // Helper that evaluates an expression in interpreted mode
    // (use InterpretedEvaluator or Mvel3InterpreterVisitor directly)

    @Test
    void interpretedTupleHasInternedSignatureKey() {
        // Evaluate: (String, Integer) pair = ("Alice", 42); pair;
        // The resulting Tuple2 should have an interned signature key
        // that is == to the programmatically interned version
        Tuple2<?, ?> result = interpretBlock("(String, Integer) pair = (\"Alice\", 42); return pair;");
        String expected = TupleTypeRegistry.intern(String.class, Integer.class);
        assertThat(result.signatureKey()).isSameAs(expected);
    }

    @Test
    void compiledAndInterpretedSignatureKeysConverge() {
        // A signature key from compiled mode (string literal)
        // and from interpreted mode (programmatic) should be ==
        String compiled = TupleTypeRegistry.intern("(String, Integer)");
        String interpreted = TupleTypeRegistry.intern(String.class, Integer.class);
        assertThat(compiled).isSameAs(interpreted);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=InterpreterTupleSignatureTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: FAIL — interpreter doesn't set signature keys

- [ ] **Step 3: Modify interpreter to intern signature keys**

In `Mvel3InterpreterVisitor.java`, find where tuples are created
(the `visitTupleExpression` or equivalent method, and the
`visitLocalVariableDeclaration` where `TupleExpr` is handled).

When the declared type is a tuple type (`(String, Integer)`), construct
the signature key from the declared element types and pass it to
`TupleN.of(...)`. Use `TupleTypeRegistry.intern(...)` to ensure
interning.

When no declared type is present (inferred), construct the key from
runtime component types: `component.getClass()` for each element.

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=InterpreterTupleSignatureTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java
git add mvel3-core/src/test/java/org/mvel3/interpreter/InterpreterTupleSignatureTest.java
git commit -m "feat(#628): interpreter interns tuple signature keys at creation time

Interpreted tuples now carry interned signature keys from declared
types or runtime component types. Compiled and interpreted keys
converge to the same interned string — pointer comparison works.

Refs #628"
```

---

## Batch 5: MvelTypes helper for external Java interop

### Task 5: MvelTypes helper class

**Files:**
- Create: `mvel3-core/src/main/java/org/mvel3/MvelTypes.java`
- Test: `mvel3-core/src/test/java/org/mvel3/MvelTypesTest.java`

**Interfaces:**
- Consumes: `ReifiableArrayList`, `ReifiableHashSet`, `ReifiableHashMap`,
  `TupleTypeRegistry.intern(...)` from Tasks 1-2
- Produces: `MvelTypes.list(Class, List)`, `MvelTypes.set(Class, Set)`,
  `MvelTypes.map(Class, Class, Map)`, `MvelTypes.tuple(Object...)`

- [ ] **Step 1: Write failing tests**

```java
package org.mvel3;

import org.junit.jupiter.api.Test;
import org.mvel3.units.Reifiable;
import org.mvel3.units.ReifiableArrayList;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MvelTypesTest {

    @Test
    void wrapListPreservesContents() {
        List<String> original = new ArrayList<>(List.of("a", "b", "c"));
        ReifiableArrayList<String> typed = MvelTypes.list(String.class, original);
        assertThat(typed).containsExactly("a", "b", "c");
        assertThat(typed).isInstanceOf(ArrayList.class);
    }

    @Test
    void wrapListHasSignatureKey() {
        ReifiableArrayList<String> typed = MvelTypes.list(String.class, List.of("a"));
        assertThat(typed.signatureKey()).isEqualTo("List<String>");
    }

    @Test
    void wrapSetHasSignatureKey() {
        var typed = MvelTypes.set(String.class, Set.of("a"));
        assertThat(typed.signatureKey()).isEqualTo("Set<String>");
        assertThat(typed).isInstanceOf(Reifiable.class);
    }

    @Test
    void wrapMapHasSignatureKey() {
        var typed = MvelTypes.map(String.class, Integer.class, Map.of("a", 1));
        assertThat(typed.signatureKey()).isEqualTo("Map<String, Integer>");
        assertThat(typed).isInstanceOf(Reifiable.class);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl mvel3-core -Dtest=MvelTypesTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: Compilation failure — `MvelTypes` does not exist

- [ ] **Step 3: Implement MvelTypes**

```java
package org.mvel3;

import org.mvel3.units.ReifiableArrayList;
import org.mvel3.units.ReifiableHashMap;
import org.mvel3.units.ReifiableHashSet;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MvelTypes {

    private MvelTypes() {}

    public static <T> ReifiableArrayList<T> list(Class<T> elementType, Collection<? extends T> source) {
        String key = ("List<" + elementType.getSimpleName() + ">").intern();
        return ReifiableArrayList.of(key, source);
    }

    public static <T> ReifiableHashSet<T> set(Class<T> elementType, Collection<? extends T> source) {
        String key = ("Set<" + elementType.getSimpleName() + ">").intern();
        return ReifiableHashSet.of(key, source);
    }

    public static <K, V> ReifiableHashMap<K, V> map(Class<K> keyType, Class<V> valueType, Map<? extends K, ? extends V> source) {
        String key = ("Map<" + keyType.getSimpleName() + ", " + valueType.getSimpleName() + ">").intern();
        return ReifiableHashMap.of(key, source);
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn test -pl mvel3-core -Dtest=MvelTypesTest`
Expected: All 4 tests PASS

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/MvelTypes.java
git add mvel3-core/src/test/java/org/mvel3/MvelTypesTest.java
git commit -m "feat(#628): add MvelTypes helper for external Java interop

MvelTypes.list(), .set(), .map() wrap externally-created collections
with interned signature keys. Opt-in from Java callers.

Refs #628"
```

---

## Batch 6: Make Tuple implement Reifiable + full build verification

### Task 6: Tuple implements Reifiable, full test suite passes

**Files:**
- Modify: `mvel3-core/src/main/java/org/mvel3/units/Tuple.java` (extend `Reifiable`)
- Test: Run full build to verify no regressions

**Interfaces:**
- Consumes: `Reifiable` from Task 2
- Produces: `Tuple extends Reifiable` — tuples and collections share the same
  type identity interface

- [ ] **Step 1: Write a test asserting Tuple is Reifiable**

```java
@Test
void tupleIsReifiable() {
    Tuple2<String, Integer> tuple = Tuple2.of("Alice", 42, "(String, Integer)");
    assertThat(tuple).isInstanceOf(Reifiable.class);
    assertThat(tuple.signatureKey()).isEqualTo("(String, Integer)");
}
```

- [ ] **Step 2: Run test to verify it fails**

Expected: FAIL — `Tuple` does not extend `Reifiable`

- [ ] **Step 3: Make Tuple extend Reifiable**

In `Tuple.java`:
```java
public sealed interface Tuple extends Reifiable permits Tuple2, Tuple3, Tuple4, Tuple5, Tuple6, Tuple7, Tuple8 {
    int arity();
    Object component(int index);
    String signatureKey();
}
```

Since `Reifiable` already declares `signatureKey()`, the method in `Tuple`
satisfies it. No changes needed to `Tuple2`-`Tuple8`.

- [ ] **Step 4: Run full build**

Run: `mvn clean test -pl mvel3-core`
Expected: All tests PASS, no regressions

- [ ] **Step 5: Commit**

```bash
git add mvel3-core/src/main/java/org/mvel3/units/Tuple.java
git commit -m "feat(#628): Tuple extends Reifiable — unified type identity interface

Tuples and reifiable collections now share the same Reifiable interface,
making signatureKey() the universal type identity mechanism for
MVEL-created generic types.

Closes #628"
```

## References

- `docs/specs/issue-628-tuple-type-registry-lazy/2026-12-12-tuple-type-registry-design.md` — design spec
- `mvel3-core/src/main/java/org/mvel3/units/Tuple.java:1-9` — sealed interface
- `mvel3-core/src/main/java/org/mvel3/units/Tuple2.java:1-49` — record with signatureKey
- `mvel3-core/src/main/java/org/mvel3/ClassManager.java:1-129` — defineHiddenClass mechanism
- `mvel3-core/src/main/java/org/mvel3/javacompiler/KieMemoryCompiler.java` — in-memory javac
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:816-824` — existing signature key emission
- `mvel3-core/src/main/java/org/mvel3/transpiler/MVELToJavaRewriter.java:927-977` — collection target type map
- `mvel3-core/src/main/java/org/mvel3/interpreter/Mvel3InterpreterVisitor.java:1416-1424` — interpreter tuple handling
- `mvel3-core/src/test/java/org/mvel3/TupleTranspilerTest.java` — existing transpiler tests
- `mvel3-core/src/test/java/org/mvel3/TupleIntegrationTest.java` — existing integration tests
- #609 — type-safe tuples parent issue
- #627 — signature key interning
- #640 — opt-in reified generics for domain classes (follow-on)
