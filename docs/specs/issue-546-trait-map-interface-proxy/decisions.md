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

## D5: Architecture — meta-model-first

**Choice:** Meta-Model-First — the meta-model is the core deliverable, with Map proxying as the first implementation on top
**Alternatives:**
- Proxy-First — no explicit meta-model, type info from Java interfaces via reflection. Simpler but can't support meta-model-only types or Casehub migration
- Tiered — implement proxy-first, design meta-model extension points but don't implement them. Risk of untested abstractions needing rework
**Rationale:** The meta-model is what makes this valuable beyond simple proxying. It's what Casehub would migrate to. It enables pluggable backing stores, schema-agnostic type descriptions, and interpreted-mode type-safe access over fully dynamic structures. The proxy is just one consumer of the meta-model. No mainstream language combines runtime trait projection, pluggable meta-model, and interpreted-mode dynamic access — this is novel.
**Trade-offs:** More upfront work; risk of over-engineering if the broader vision doesn't materialize (mitigated by Casehub as a concrete migration target)
**Sources:** Casehub platform ModelDescriptor, Casehub neocortex Thing/SchemaField, Groovy withTraits, Kotlin by-delegation, TypeScript structural typing, Self slot-based objects
**Exploration:** deep-analysis
**Status:** captured

## D6: Reasoning scope — meta-model is vocabulary, not engine

**Choice:** The meta-model captures type hierarchies, property constraints, and subsumption relationships, but does NOT include a reasoning engine. Rule-driven trait inference, DL reasoning, etc. are consumers of the meta-model, not part of it.
**Alternatives:**
- Include lightweight DL reasoner — powerful but adds complexity and opacity
- Exclude subsumption/hierarchy from meta-model — simpler but limits future reasoning consumers
**Rationale:** Casehub kept trait rules simple (pattern-matching over knowledge graphs, not logical inference) because it's an information system. MVEL sits lower in the stack — the meta-model should be rich enough to support different reasoning approaches without being opinionated about which one. "The meta-model is the vocabulary, not the engine."
**Trade-offs:** Type hierarchy and subsumption must be modeled even though no reasoner exists yet — cost of carrying unused structure
**Sources:** Casehub TraitApplicationDecorator/RuleCondition, Drools Rete/PHREAK, DL reasoning discussion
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
