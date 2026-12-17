## D1: Scope depth — foundation first

**Choice:** Build meta-model + accessor abstraction as the foundation, then Map proxying as the first implementation
**Alternatives:**
- Map proxying only — simpler #546, but needs refactoring when pluggable stores arrive
- Thin abstraction — accessor interface defined but only MapAccessor implemented, meta-model deferred
**Rationale:** The meta-model is the central piece of the architecture. Building it first avoids rework when JSON Schema, POJOs, and other backing stores are added. Casehub may migrate to this meta-model, so getting it right matters.
**Trade-offs:** More upfront work for #546; risk of over-engineering if requirements shift
**Sources:** Casehub platform ModelDescriptor, Casehub neocortex Thing/SchemaField, issue #546
**Exploration:** quick
**Status:** captured

## D2: Cast target types

**Choice:** All three — interfaces, abstract classes, and meta-model-only types
**Alternatives:**
- Interfaces only — simplest (JDK Proxy), but limits use cases
- Interfaces + abstract classes — adds bytecode generation complexity
**Rationale:** MVEL interpreted mode enables type-safe Java-like syntax over fully dynamic structures with no code generation. Meta-model-only types (defined by JSON Schema with no Java class) are the most valuable use case — the interpreter resolves properties against the meta-model directly.
**Trade-offs:** Abstract class proxying needs ByteBuddy or similar; meta-model-only types need the interpreter to resolve against the meta-model without a Java class
**Sources:** Issue #546 acceptance criteria, user discussion on interpreted mode value proposition
**Exploration:** quick
**Status:** captured

## D3: Property type richness

**Choice:** Full type system — scalars, nested types, collections (List/Set/Map of typed elements), arrays
**Alternatives:**
- Scalars + nested types only — no collection support initially
- Scalars only — nesting handled only via Java interface type info
**Rationale:** Casehub platform's ModelDescriptor already has ValueKind with ENTITY, LIST, ENUM. MVEL's meta-model needs to be a superset for migration. Collections are essential for real-world data models.
**Trade-offs:** More complex meta-model API; collection proxying (List<Employee> where each element is proxied) adds implementation complexity
**Sources:** Casehub platform PropertyDescriptor/ValueKind, Casehub neocortex SchemaField (collection flag)
**Exploration:** quick
**Status:** captured

## D4: Proxy mutability

**Choice:** Read-write — setters delegate to the backing store
**Alternatives:**
- Read-only — mutation through original object only (Casehub neocortex pattern)
- Configurable per-type — meta-model marks each type as mutable or immutable
**Rationale:** Assignment is a core MVEL operation. `((Foo) map).bar = "hello"` delegating to `map.put("bar", "hello")` is natural and expected. Aligns with the issue's "getter/setter delegation" wording.
**Trade-offs:** Mutation through proxy means changes go directly to backing store — no validation layer unless the accessor provides one
**Sources:** Issue #546 ("getter/setter delegation"), MVEL assignment semantics
**Exploration:** quick
**Status:** captured
