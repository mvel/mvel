# Decisions — #628 TupleTypeRegistry Lazy Reification

## D1: No JVM instanceof for tuple type discrimination

**Choice:** Pattern matching on tuples is always rewritten to component-level type checks + signature key comparison — never `instanceof` on a reified class
**Alternatives:**
- Generate concrete record classes and use `instanceof` — not feasible because the class doesn't exist at compile time (lazy generation)
**Rationale:** JVM `instanceof` requires a class known at compile time. Lazy-generated classes can't participate in static type checks in transpiled code.
**Trade-offs:** Pattern matching requires specialised rewriting in the transpiler/interpreter rather than leveraging JVM dispatch
**Sources:** #609 design, Tuple2.java, ClassManager.java
**Exploration:** quick
**Status:** captured

## D2: Dual-store signature key registry — static fast path, dynamic concurrent path

**Choice:** Two stores keyed by provenance, not by compilation mode:
- **Static** (types visible in source — both compiled and interpreted): plain `HashMap`, populated once at parse/compile time, immutable at runtime. Fastest path. Transpiler emits string literals (auto-interned by JVM); interpreter resolves declared types at parse time.
- **Dynamic** (types only known at runtime — variable values): `ConcurrentHashMap`, thread-safe, used only when static resolution is impossible.
- Runtime discriminator selects which store, avoiding concurrency overhead on the static path.
- Comparison uses `.equals()` (which checks `==` first). Optimize to `==`-only later if profiling shows need.
**Alternatives:**
- Single global `ConcurrentHashMap` — unnecessary concurrency overhead on the static path
- `String.intern()` — JVM string pool has its own contention and no eviction
- Reified concrete classes as type identity — same `instanceof` problem as D1
**Rationale:** Statically-known types are the common case in both modes. Giving them a lock-free, immutable lookup avoids paying for concurrency that only the dynamic path needs.
**Trade-offs:** Two stores adds complexity; dynamic path has ConcurrentHashMap overhead. Static path has zero overhead after setup.
**Sources:** #627 (signature key interning), Tuple2.java signatureKey field, first-principles analysis of comparison costs
**Exploration:** deep-analysis
**Status:** revised

## D3: Tuple carries a reference, not a wrapper

**Choice:** No new object allocation per tuple. The signature key field stays a `String` — a pointer to an interned string. No `TupleSignature` wrapper object.
**Alternatives:**
- `TupleSignature` wrapper object — adds allocation per tuple, defeats "cheap" goal
- Lazy wrapper with volatile field — records can't have mutable instance fields
**Rationale:** Tuples must be allocation-cheap. One pointer overhead for the signature key is the minimum.
**Trade-offs:** None — this is strictly cheaper than alternatives
**Sources:** Tuple2.java existing record design
**Exploration:** quick
**Status:** captured

## D4: Reification is lazy and optional

**Choice:** `TupleTypeRegistry` maps signature key → lazily generated concrete class via KieMemoryCompiler + ClassManager.define(). Only triggered on demand. Zero cost unless reification is actually used.
**Alternatives:**
- Eager reification at tuple creation — wasteful, most tuples never need it
- No reification at all — closes the door on future use cases
**Rationale:** Pay-as-you-go. The signature key is always present; the concrete class is generated only when something explicitly asks for it.
**Trade-offs:** First reification of a given type has compilation latency
**Sources:** #609 design decisions, ClassManager.java, KieMemoryCompiler.java
**Exploration:** quick
**Status:** captured

## D5: Reifiable collections via subclassing

**Choice:** `ReifiableArrayList`, `ReifiableLinkedList`, `ReifiableHashSet`, `ReifiableTreeSet`, `ReifiableHashMap` etc. — each extends the JDK type with a `signatureKey` field. MVEL collection literals produce these types. One pointer overhead per instance.
**Alternatives:**
- External identity map (WeakHashMap<Object, String>) — GC pressure, synchronization overhead
- Wrapper/decorator pattern — breaks `instanceof` on the original type
**Rationale:** Subclassing preserves `instanceof` compatibility (`ReifiableArrayList instanceof ArrayList` is true). Minimal overhead.
**Trade-offs:** `getClass() == ArrayList.class` is false for MVEL-created lists. Proliferation of trivial subclasses.
**Sources:** Discussion of collection literal target typing from #609, #622
**Exploration:** quick
**Status:** captured

## D6: `[...]` literal targets any concrete collection type

**Choice:** Target type determines collection implementation: `LinkedList<String> x = [...]` → LinkedList, `TreeSet<String> x = [...]` → TreeSet, etc.
**Alternatives:**
- Limit to List/Set/Map interfaces only — artificially restricts what users can do
**Rationale:** The transpiler already knows the target type. Mapping to concrete constructors is mechanical.
**Trade-offs:** More constructor mappings to maintain in the transpiler
**Sources:** #609 syntax design, #622 (array type unified literal)
**Exploration:** quick
**Status:** captured
**Depends on:** D5

## D7: External Java code uses a helper for type-aware collections

**Choice:** `MvelTypes.list(String.class, myList)` or similar helper wraps an externally-created collection with type info. Opt-in from the Java caller.
**Alternatives:**
- Automatic type inference from contents — fails for nulls, subtypes, empty collections
- Annotation-based detection — requires modifying external classes
**Rationale:** Clean boundary: MVEL-created = typed automatically, external = opt-in via helper. No magic.
**Trade-offs:** Java callers who want type info must use the helper
**Sources:** Discussion of compiled vs interpreted mode parity
**Exploration:** quick
**Status:** captured
**Depends on:** D5
