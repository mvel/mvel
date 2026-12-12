# TupleTypeRegistry — Lazy Reification via Signature Interning

**Issue:** mvel/mvel#628
**Depends on:** #609 (type-safe tuples), #627 (signature key interning)
**Follow-on:** #640 (opt-in reified generics for domain classes)
**Date:** 2026-12-12

## Problem

Java's type erasure loses per-position types on generic classes at runtime.
`Tuple2<String, Integer>` and `Tuple2<Integer, String>` have the same
`.class`. Pattern matching, type discrimination, and runtime type checks
on tuples and collections all break under erasure.

## Solution: interned signature keys + lazy reification

### Type identity via interned strings

Every MVEL-created tuple and collection carries a **signature key** — an
interned string like `"(String, Integer)"` or `"List<String>"`. Type
identity is pointer comparison (`==`), not string comparison.

Two construction paths, same result:

- **Literal** (compiled mode): the transpiler emits the signature as a
  string literal — auto-interned by the JVM, zero cost
- **Programmatic** (interpreted mode): built from component `Class<?>`
  values at creation time, interned on demand via the registry — one-off
  cost per unique type combination, cached thereafter

### No `instanceof` on reified classes

Lazily-generated classes don't exist at compile time, so they can't
appear in `instanceof` checks in transpiled code. Pattern matching on
tuples is rewritten to component-level type checks:

```java
// MVEL: case (String name, int age)
// Transpiled:
if (x instanceof Tuple2<?,?> t
    && t.signatureKey() == "(String, Integer)")
```

Or with component inspection when the signature key is absent:

```java
if (x instanceof Tuple2<?,?> t
    && t.component1() instanceof String name
    && t.component2() instanceof Integer age)
```

### Lazy reification

`TupleTypeRegistry` maps signature key → concrete class. The class is
generated via KieMemoryCompiler + ClassManager.define() **only when
explicitly requested**. Zero cost otherwise.

### Compiled/interpreted parity

Both modes produce tuples with the same interned signature key. The
interpreter resolves the key at tuple creation time (from the AST's
declared types or from component runtime types) and passes the interned
string to `TupleN.of()`. Same pointer, same `==` semantics.

## Reifiable collections

MVEL collection literals produce reifiable subclasses of JDK types:

| MVEL type | Runtime class | JDK parent |
|-----------|--------------|------------|
| `List<T>` | `ReifiableArrayList<T>` | `ArrayList<T>` |
| `LinkedList<T>` | `ReifiableLinkedList<T>` | `LinkedList<T>` |
| `Set<T>` | `ReifiableHashSet<T>` | `HashSet<T>` |
| `TreeSet<T>` | `ReifiableTreeSet<T>` | `TreeSet<T>` |
| `Map<K,V>` | `ReifiableHashMap<K,V>` | `HashMap<K,V>` |

Each adds one field: `String signatureKey`. One pointer overhead per
instance. `instanceof ArrayList` etc. still works.

### `[...]` literal target typing

The target type determines the collection implementation:

```mvel
List<String> x = ["a", "b", "c"];         // → ReifiableArrayList
LinkedList<String> x = ["a", "b", "c"];   // → ReifiableLinkedList
Set<String> x = ["a", "b", "c"];          // → ReifiableHashSet
TreeSet<String> x = ["a", "b", "c"];      // → ReifiableTreeSet
```

### External Java interop

Java code that creates collections outside MVEL can opt in via a helper:

```java
MvelTypes.list(String.class, myList)  // wraps with signature key
```

Without the helper, externally-created collections have erased generics
— same as standard Java.

## Scope boundary

This mechanism covers:
- **Tuples** — MVEL owns the classes, signature key is native
- **Collections** — subclassed JDK types carry the key
- **External opt-in** — via helper class

It does **not** cover arbitrary Java generics (`Optional<T>`, user domain
classes). That's addressed by #640 (opt-in reification via interface or
annotation).

## Components

### `TupleTypeRegistry` (`org.mvel3.units`)

- `String intern(Class<?>... componentTypes)` — builds and interns the
  signature key for a given type combination. Idempotent, thread-safe.
- `Class<?> reify(String signatureKey)` — lazily generates a concrete
  record class for the given signature. Cached after first generation.
- Internal cache: `ConcurrentHashMap<String, Class<?>>` for reified classes.
  Signature interning uses `String.intern()`.

### Reifiable collection classes (`org.mvel3.units`)

- `ReifiableArrayList<T>`, `ReifiableLinkedList<T>`, `ReifiableHashSet<T>`,
  `ReifiableTreeSet<T>`, `ReifiableHashMap<K,V>`
- Each: extends parent, adds `String signatureKey` field, factory method
  `of(String signatureKey, Collection/Map source)`

### `MvelTypes` helper (`org.mvel3`)

- `static <T> ReifiableArrayList<T> list(Class<T> elementType, List<T> source)`
- `static <T> ReifiableHashSet<T> set(Class<T> elementType, Set<T> source)`
- `static <K,V> ReifiableHashMap<K,V> map(Class<K> keyType, Class<V> valueType, Map<K,V> source)`

### Transpiler changes

- Collection literal creation emits `ReifiableArrayList` etc. instead of
  raw JDK types, with signature key when target type is declared
- Target type resolution expanded to concrete types (LinkedList, TreeSet, etc.)

### Interpreter changes

- Tuple creation: resolve and intern signature key from AST declared types
  or component runtime types before passing to `TupleN.of()`
- Collection creation: produce `Reifiable*` instances with signature keys

## Testing

- Signature interning: same key from literal and programmatic paths are `==`
- Reifiable collections: `instanceof` compatibility with JDK parent types
- Target type resolution: `[...]` assigned to LinkedList, TreeSet, etc.
- Pattern matching: component-level type checks with signature keys
- Compiled/interpreted parity: same tuple from both modes has same signature key
- Thread safety: concurrent reification of the same signature key

## References

- #609 — type-safe tuples design (parent issue)
- #627 — tuple signature key interning (dependency)
- #622 — `[T]` immutable sequence type / unified literal
- #640 — opt-in reified generics for domain classes (follow-on)
- `Tuple.java`, `Tuple2.java` — existing sealed interface and records
- `ClassManager.java` — defineHiddenClass mechanism
- `KieMemoryCompiler.java` — in-memory javac
- `TupleTranspilerTest.java`, `TupleIntegrationTest.java` — existing test coverage
