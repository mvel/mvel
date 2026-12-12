# Work Notes — mvel/mvel#628 TupleTypeRegistry Lazy Reification

## 2026-12-12 — Session 1 (complete)

### What was done

- Brainstormed design: interned signature keys, dual-store registry (static HashMap + dynamic ConcurrentHashMap), reifiable collection subclasses
- Implemented and committed:
  - `TupleTypeRegistry` — stateless `buildKey()` + instance-scoped `resolve()` with HashMap deduplication
  - `Reifiable` interface + 5 collection subclasses (ReifiableArrayList, ReifiableLinkedList, ReifiableHashSet, ReifiableTreeSet, ReifiableHashMap)
  - `Tuple extends Reifiable`
  - Transpiler integration — `COLLECTION_TYPE_MAP` expanded, `buildCollectionFromLiteral` passes signature keys
  - `MvelTypes` helper — `list()`, `set()`, `map()` for external Java interop
  - Review fixes — removed dead Map/HashMap entries, added null guards, removed redundant signatureKey() from Tuple
  - Design spec updated with D2 revision (dual-store: static HashMap + dynamic ConcurrentHashMap)
  - Diary entry: "Reified Generics Without the Overhead"
- Filed follow-on issues:
  - #640 — opt-in reified generics for domain classes
  - #641 — interpreter tuple creation parity
  - #642 — interpreter signature key interning (depends on #641)

### Key design decisions

- **No `String.intern()`** — scoped deduplication via registry instance's HashMap instead
- **Dual-store architecture** (D2 revision): static path uses plain HashMap (immutable after setup, both compiled and interpreted modes), dynamic path uses ConcurrentHashMap (runtime-only types). Static path is the fast path.
- **`.equals()` for comparison** — `String.equals()` already checks `==` first. Optimize to `==`-only later if profiling shows need.
- **`Set` maps to `LinkedHashSet`** (not reifiable) to preserve insertion order
- **Interpreter tuple creation doesn't exist yet** — deferred to #641. TupleTypeRegistry is infrastructure waiting for consumers.

### What's next in queue

- #641 — interpreter tuple creation parity
- #642 — interpreter signature key interning (wires up TupleTypeRegistry in interpreter)
- #610 — fuzzy membership values (pushed down when #641 was prioritized)

### Notes for next session

- The current `TupleTypeRegistry` implementation only has the static-path `HashMap`. The dynamic-path `ConcurrentHashMap` should be added when #642 wires up interpreted mode.
- Review finding about `MvelTypes` not interning keys: by design — `.equals()` is the comparison mechanism, not `==`.
- Research on Ceylon/Kotlin reified generics filed as context in #640.
