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

## D7: Properties and relations unified

**Choice:** A property whose type is another TypeDescriptor implicitly defines a relation. No separate RelationDescriptor.
**Alternatives:**
- Separate RelationDescriptor with source/target/direction — richer for graph-oriented use cases, closer to Casehub platform's model
- Unified with optional relation metadata — properties by default, optionally annotated with direction/inverse
**Rationale:** Simpler API, fewer concepts. Relations are just typed properties with cardinality. For MVEL's use case (typed access to data), the distinction between "property" and "relation" is unnecessary at the meta-model level. Graph-oriented concerns (bidirectional navigation, inverse relations) can be layered on top by consumers like Casehub.
**Trade-offs:** Consumers needing explicit relation semantics (direction, inverse) must layer that on top
**Sources:** Casehub platform RelationDescriptor, Casehub neocortex edge types
**Exploration:** quick
**Status:** captured

## D8: Build MVEL's own meta-model

**Choice:** Build MVEL's own meta-model, taking patterns from JavaParser's PropertyMetaModel/BaseNodeMetaModel but with a clean API. Contribute JavaParser meta-model/AST separation as a separate effort later.
**Alternatives:**
- Extract core from JavaParser — refactor javaparser-mvel to separate property-metadata from AST operations, build on that. More upfront work, shared foundation.
- Adapt at boundary — MVEL's own meta-model plus an adapter to import from JavaParser's meta-model. Two meta-models in the dependency chain.
**Rationale:** JavaParser's API has Optional overuse and AST-specific concerns entangled with property metadata. Building MVEL's own is faster, purpose-built for trait proxying, and produces a cleaner API. The patterns (name, type, cardinality, optionality, type reference for nesting) transfer directly.
**Trade-offs:** Duplicates core concepts from JavaParser's meta-model; potential future alignment work if JavaParser separation happens
**Sources:** JavaParser BaseNodeMetaModel, PropertyMetaModel, MetaModelRegistry
**Exploration:** deep-analysis
**Status:** captured

## D9: Package naming

**Choice:** `org.mvel3.trait`
**Alternatives:**
- `org.mvel3.metamodel` — signals meta-model as primary concept, aligns with JavaParser naming
- `org.mvel3.type` — broader but may conflict with existing `Type` class
**Rationale:** "Trait" signals what this is about — typed views over data. Clean, short, memorable. The meta-model serves the trait system, not the other way around.
**Trade-offs:** None significant
**Exploration:** quick
**Status:** captured

## D10: Module placement

**Choice:** Lives in mvel3-core
**Alternatives:**
- New mvel3-trait module — cleaner separation but the interpreter/transpiler both need it, so core would depend on it anyway
**Rationale:** The meta-model integrates deeply with the interpreter (`visitCastExpression`) and transpiler (`processCastExpr`). Separate module adds dependency management overhead for no real benefit.
**Trade-offs:** Core module gets larger
**Exploration:** quick
**Status:** captured

## D11: Abstract class proxying in #546

**Choice:** Include in #546 — add ByteBuddy dependency, implement proxy for abstract classes
**Alternatives:**
- Defer to follow-up — design for it but implement only interfaces + meta-model-only types. Less scope, no new dependency.
**Rationale:** User wants all three cast targets delivered together.
**Trade-offs:** New dependency (ByteBuddy); increases scope
**Depends on:** D2 (all three cast targets)
**Exploration:** quick
**Status:** captured

## D12: Missing property behavior

**Choice:** Null for optional properties, throw for required properties (per meta-model's `required` flag)
**Alternatives:**
- Always null (lenient, Casehub-style) — never throws on missing data
- Always throw (strict) — data must conform to type
**Rationale:** The meta-model explicitly models optionality via the `required` flag. Missing required property is a data error that should fail fast. Missing optional property is normal and returns null.
**Trade-offs:** Consumers must correctly mark optionality in the meta-model; incorrect `required` flags cause runtime errors
**Sources:** Casehub neocortex Optional.empty() pattern (lenient), PropertyDescriptor.required
**Exploration:** quick
**Status:** captured

## D13: Type coercion in proxies

**Choice:** Reuse the interpreter's existing `castTo()` coercion pattern in the proxy's invocation handler. When the backing store returns a String but the meta-model says int, the proxy coerces using the same numeric narrowing/widening and string-to-number parsing.
**Alternatives:**
- No coercion (strict typing) — backing store must return the right type
- Custom coercion registry — pluggable coercion functions per type pair
**Rationale:** MVEL's interpreter already handles numeric coercion, string-to-number, etc. in `castTo()`. Reusing that logic keeps behavior consistent between proxied and non-proxied access.
**Trade-offs:** Ties proxy coercion to interpreter coercion logic; if they diverge, behavior becomes inconsistent
**Sources:** Mvel3InterpreterVisitor.castTo() (line 1357), CoerceRewriter (transpiler)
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
