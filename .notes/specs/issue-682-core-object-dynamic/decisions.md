## D1: Routing is an accessor/proxy concern, not a type concern

**Choice:** TypeDescriptor declares ALL properties for the trait (name, age, salary, department). The system determines at proxy creation time which properties belong to the core (by reflecting on the core class) and which are dynamic (everything else). TypeDescriptor and PropertyDescriptor are unchanged.
**Alternatives:**
- Hierarchy-routed split — Person TypeDescriptor for core, Employee for dynamic. Rigid: forces hierarchy to mirror core/dynamic split.
- Explicit property tagging — PropertyDescriptor gains a `source` field. Leaks implementation into the type model.
**Rationale:** The TypeDescriptor describes WHAT properties a type has. The DataAccessor/proxy describes HOW to get/set them. Keeping those orthogonal is cleaner and more flexible.
**Trade-offs:** No compile-time enforcement of core vs dynamic split
**Undeclared property policy (core+dynamic proxy):** A MVEL expression accessing a property not declared in the TypeDescriptor via a core+dynamic proxy throws `TraitPropertyException`. TypeDescriptor is the closed schema for the proxy. The property ordinal table has no entry for the property, so dispatch is impossible. Single-target proxies retain their existing behaviour (return null/default for undeclared properties) for backward compatibility.
**Sources:** Drools CoreWrapper prior art, issue #682, #546 design spec
**Exploration:** deep-analysis
**Status:** captured

## D2: Proxy holds two references — any class as core

**Choice:** The proxy (InvocationHandler or generated class) holds separate references to the core object and the dynamic store. Any class can be a core — no wrapper, no marker interface, no code generation to make the core "traitable." The routing table (D3) reflects on whatever class the core happens to be. The dynamic store is proxy-managed (a Map provided at proxy creation time). SubjectKeyedMapDataAccessor is NOT used in the two-reference path — it serves the single-target path (see D6).
**Alternatives:**
- Drools CoreWrapper pattern — ASM-generate a subclass of the core that implements TraitableBean and carries the dynamic map. Powerful but requires runtime code generation and couples the core's identity to a generated wrapper.
- Single target with CompositeDataAccessor — a DataAccessor that holds core+dynamicStore internally and routes by property name using a `Set<String>` of core property names. This appears to preserve the existing InvocationHandler unchanged, but requires either: (a) a wrapper target object (same problem as CoreWrapper), or (b) a per-instance stateful DataAccessor that holds both references and ignores the `target` passed to `get(target, name)`. Option (b) makes DataAccessor stateful per-proxy-instance, breaking the existing design where ReflectiveDataAccessor and MapDataAccessor are stateless and shared across all proxies of the same type. D2 keeps routing in the InvocationHandler (the proxy layer, where it belongs) and DataAccessors stateless and reusable. The performance difference between HashSet<String> and BitSet routing is negligible for the JDK Proxy path — the argument for CompositeDataAccessor's simplicity doesn't survive the stateless DataAccessor constraint.
- Core carries its own dynamic store (Drools TraitableBean marker) — requires the core to implement an interface.
**Rationale:** Two references enable direct dispatch with no intermediate layer. The Drools CoreWrapper was needed because Drools' proxy expected a single TraitableBean target. MVEL3's two-reference design sidesteps that — the proxy handles the split internally. Any POJO works as a core without adaptation.
**Trade-offs:** Proxy creation API needs both core and dynamic store as arguments. No opt-in interface for cores that want to manage their own dynamic store (can be added later if needed).
**equals() contract:** `proxy1.equals(proxy2)` iff `typeDescriptor.name()` equal AND `core.equals(other.core)` AND `dynamicStore.equals(other.dynamicStore)`. This correctly identifies two proxies over the same core+store as equal, and two proxies over the same core with different stores as distinct. The existing `hashCode` follows: `typeDescriptor.name().hashCode() * 31 * 31 + core.hashCode() * 31 + dynamicStore.hashCode()`.
**Sources:** Drools `TraitCoreWrapperClassBuilderImpl` — generated wrappers for any class; `CoreWrapper` interface
**Exploration:** deep-analysis
**Status:** captured

## D3: BitSet routing table, precomputed at proxy creation time

**Choice:** At proxy creation time, reflect on the core class. Assign each TypeDescriptor property an ordinal. Build a BitSet where bit `i` = 1 means property `i` routes to the core, bit `i` = 0 means dynamic store. Per-access dispatch is `IdentityHashMap<Method, Integer>` ordinal lookup (JDK Proxy reuses Method objects per method across invocations, so identity keying is correct and avoids string parsing) followed by a single `mask.get(ordinal)` bit operation. Follows Drools' `TraitRegistryImpl.bind()` pattern: for each trait field, check if the traitable (core) has a matching field by alias → set bit.
**Alternatives:**
- HashMap<String, Route> per access — ~20-50ns overhead per property access, requires string parsing on every access
- Array scan with Method identity — fast for < 15 properties but linear
- Per-access runtime resolution (try core, fall back to dynamic) — simplest but slowest
- HashMap<String, Integer> for ordinal lookup — requires property name resolution (strip "get"/"is", decapitalize) on every access; IdentityHashMap<Method, Integer> avoids this since JDK Proxy reuses Method objects
**Rationale:** BitSet.get() is a single bit operation on a long word — the fastest possible dispatch decision. Combined with IdentityHashMap<Method, Integer> for ordinal lookup (zero string parsing cost), total dispatch cost is a single identity lookup plus a bit operation. This is the same pattern Drools used successfully, minus the ASM code generation.
**Trade-offs:** Requires ordinal assignment at proxy creation time; routing table must be rebuilt for different core+trait combinations
**Routing table caching:** The complete dispatch structure for a `(TypeDescriptor name, coreClass)` pair is fully deterministic and immutable once built. The cache value is a `RoutingTable` record holding the BitSet mask AND the `IdentityHashMap<Method, Integer>` ordinal map — both require the same `getMethods()` reflection to build, so caching only the BitSet would still force ordinal map reconstruction on every proxy creation. `ConcurrentHashMap<Pair<String, Class<?>>, RoutingTable>` cached in MetaModel eliminates all repeated reflection (~1-2µs per `getMethods()` call). For the LambdaMetafactory strategy (D4), bound functional interfaces are also deterministic per (TypeDescriptor, coreClass) and are stored in the same cache entry — a strategy-specific extension of RoutingTable, not a parallel cache. Cache invalidation is never needed — TypeDescriptors are registered once and classes don't change. This is a standard optimization, not an optional extension.
**Sources:** Drools `TraitRegistryImpl.bind()`, `AbstractProxyClassBuilderImpl.shedField()`, `isSoftField()` — BitSet mask pattern
**Exploration:** deep-analysis
**Status:** revised — cache value widened from BitSet to RoutingTable record (BitSet + ordinal map + strategy-specific extensions, R2-02)

## D4: Dispatch strategy is pluggable

**Choice:** The dispatch mechanism is strategy-based, selectable via MetaModel builder method (e.g. `MetaModel.builder().dispatchStrategy(DispatchStrategy.LAMBDA_META_FACTORY)`). All strategies use the same precomputed BitSet routing table — they differ in HOW the per-property dispatch is implemented after the routing decision.
**Alternatives:**
- Single fixed strategy — simpler but no performance tuning option
- System property selection — global, not per-MetaModel; less flexible
**Strategies:**
- **JDK Proxy + BitSet (default):** InvocationHandler with BitSet mask + IdentityHashMap<Method, Integer> ordinal lookup. Per-access: ordinal lookup (identity hash, no string parsing) + `mask.get(ordinal)` + dispatch. No code generation. Suitable for scripting contexts.
- **LambdaMetafactory-based (high-performance):** At proxy creation, for each TypeDescriptor property where bit=1 (core), bind a `MethodHandle` to the core class getter and wrap it via `LambdaMetafactory` into a functional interface. For bit=0 properties (dynamic), use the dynamic accessor as before. Per-access: identity-keyed functional interface lookup + direct call. No runtime compiler required — uses JVM-native `invokedynamic`. First creation pays `LambdaMetafactory.metafactory()` cost per property; the resulting functional interface is cached per (TypeDescriptor, coreClass) pair. This is the pattern used by Hibernate, Jackson, and Spring Boot for high-performance bean access.
- Future: ByteBuddy class generation, etc.
**BitSet in LambdaMetafactory strategy:** The BitSet is still used at proxy creation to determine which properties get bound MethodHandles (bit=1) versus which properties remain dynamically dispatched (bit=0). The BitSet is a generation-time artefact — it does not persist as a runtime structure in the generated functional interface. The routing outcome is baked into which properties have bound MethodHandles.
**Rationale:** Different use cases have different performance profiles. A rules engine needs zero-overhead dispatch; a scripting context tolerates InvocationHandler overhead. LambdaMetafactory avoids any runtime compiler dependency while achieving JVM-native performance. Strategy selection via MetaModel builder is per-instance and type-safe. Drools experience: runtime ASM generation was fast but painful to maintain — LambdaMetafactory is a better high-performance path.
**Trade-offs:** More code paths to test and maintain. LambdaMetafactory requires accessible getters (public or with lookup access).
**Sources:** Drools experience — runtime ASM generation was fast but painful to maintain; Java LambdaMetafactory / invokedynamic for high-performance bean access
**Exploration:** quick
**Status:** revised — replaced KieMemoryCompiler-based generated source with LambdaMetafactory; added strategy selection API; clarified BitSet role per strategy

## D8: TraitProxy.create() overload for core+dynamic

**Choice:** Add a new overload: `TraitProxy.create(MetaModel, String typeName, Object core, Object dynamicStore)`. The existing single-target `create(MetaModel, String typeName, Object target)` stays unchanged for Map-only, POJO-only, or SubjectKeyedMapDataAccessor-backed proxying (#546 behavior, see D6). The two-reference overload resolves accessors for both references independently: `MetaModel.findAccessor(core)` for the core (typically ReflectiveDataAccessor) and `MetaModel.findAccessor(dynamicStore)` for the dynamic store (typically MapDataAccessor for a Map). SubjectKeyedMapDataAccessor is NOT used in this path — it serves the single-target path where the accessor manages subject-keyed routing internally.
**Null contract:** `dynamicStore` must not be null — `IllegalArgumentException` is thrown with message "dynamicStore must not be null; use create(MetaModel, typeName, target) for single-target proxying." NPE is uninformative; silently creating an empty disconnected HashMap would be surprising; delegating to single-target behaviour would silently make all dynamic properties return null/default.
**Same-object edge case:** Providing the same Map object for both `core` and `dynamicStore` is a supported edge case. `ReflectiveDataAccessor` on a Map finds no domain getters, so ALL TypeDescriptor properties route to bit=0 (dynamic store). The dynamic accessor then reads from the same Map as the core reference. This behaves as a Map-only proxy and is documented behaviour.
**Alternatives:**
- Varargs `create(MetaModel, String, Object...)` — more extensible but less type-safe, ambiguous intent
- Builder pattern — `TraitProxy.builder().metaModel(mm).type("Employee").core(person).dynamicStore(map).build()` — over-engineered for two arguments
**Rationale:** Two signatures capture two distinct use cases: single-target (#546) and core+dynamic (#682). Clear intent, no ambiguity. The dynamic store's DataAccessor is resolved by `MetaModel.findAccessor(dynamicStore)` — Map gets MapDataAccessor.
**Trade-offs:** If a third target type is needed in the future, another overload or a different pattern would be required
**Sources:** Existing `TraitProxy.create()` API from #546
**Exploration:** quick
**Status:** revised — added null contract; documented same-object edge case; removed incorrect SubjectKeyedMapDataAccessor from accessor detection (R2-01)

## D7: Eager castability check at proxy creation

**Choice:** When `TraitProxy.create(metaModel, "Employee", core, store)` is called, verify that every required Employee property (per `PropertyDescriptor.required()`) is satisfiable — either the core class has a matching getter (hard field) or the dynamic store has the key. Fail fast with `TraitPropertyException` listing the missing properties.
**Cost breakdown:**
- Core required properties: zero additional cost — the routing table build already determines whether each property has a core getter (bit=1 means getter found; a required property with bit=0 immediately fails). No extra work beyond what D3 already does for the core.
- Dynamic required properties: O(required dynamic properties) additional `dynamicStore.has(propertyName)` calls beyond the routing table build. D3's routing table build reflects only on the core class — it does not inspect the dynamic store. The castability check is therefore cheap for core properties and O(required dynamic props) for dynamic properties. For typical TypeDescriptors with few required dynamic properties, this cost is negligible but non-zero.
**Snapshot semantics:** The castability check is a point-in-time snapshot at proxy creation. It does not establish a contract that required properties remain present after creation. Callers who remove required properties from the dynamic store after proxy creation will encounter null returns or DataAccessor-level errors at access time — the proxy issues no warning. For use cases where the dynamic store is populated after proxy creation, mark properties as optional (`required = false`) or populate the store before calling `create()`.
**Alternatives:**
- Lazy at access time — create proxy without checking, missing required properties throw on first access. More permissive (dynamic stores can be populated after proxy creation) but errors surface late and unpredictably.
- No check — trust the caller. Fast but dangerous.
- Explicit `MetaModel.validate(typeName, core, store)` separate from creation — allows callers to validate at a time of their choosing. Does not solve the mutability problem (the store can still be mutated after validation). Weakens the fail-fast intent without meaningful benefit.
**Rationale:** Fail-fast surfaces configuration errors at the point where the user can fix them. Separating validate() from create() just moves the check without solving mutability. Drools trait donning checked compatibility at don() time — same principle.
**Trade-offs:** Dynamic stores that are populated lazily (after proxy creation) can't use this pattern for required properties — they'd need to mark properties as optional or use the lazy strategy
**Sources:** Drools trait donning checked compatibility at don() time
**Exploration:** quick
**Status:** revised — corrected cost claim (D3 does not check dynamic store; dynamic required props cost O(n) has() calls); added snapshot semantics note; added explicit rejection of validate()-as-alternative

## D6: SubjectKeyedMapDataAccessor for multi-object dynamic store

**Choice:** Define `SubjectKeyedMapDataAccessor implements DataAccessor` backed by `Map<Object, Map<String, Object>>` where the outer key is the core object reference (the subject). `get(target, property)` → `outerMap.get(target).get(property)`. `has(target, property)` → `outerMap.containsKey(target) && outerMap.get(target).containsKey(property)`. This provides subject-keyed dynamic storage without defining a new interface. External semantic triple stores (Jena, RDF4J) implement DataAccessor directly — MVEL's concern is not to define an RDF contract.
**Proxy path:** SubjectKeyedMapDataAccessor serves the **single-target** proxy path only — `create(mm, typeName, core)` with SubjectKeyedMapDataAccessor registered in MetaModel for the core's type. The accessor's `target` parameter IS the core object (the subject key into the outer map). It is NOT compatible with the two-reference overload (D8), where the InvocationHandler calls `dynamicAccessor.get(dynamicStore, propName)` — SubjectKeyedMapDataAccessor expects the core as target, but the two-reference handler passes the store. These are complementary patterns: SubjectKeyedMapDataAccessor for a global subject-keyed store shared across multiple cores; per-proxy Map + MapDataAccessor for the explicit core+dynamic split (D8).
**Alternatives:**
- Separate TripleStore interface (`get(subject, predicate)`, `set(subject, predicate, object)`, `has(subject, predicate)`, `propertyNames(subject)`) with `TripleStoreDataAccessor implements DataAccessor` bridge. Rejected: the interface is structurally identical to DataAccessor with parameter names changed; the bridge is a near-empty pass-through; a new interface that can't serve as an RDF adapter (single-valued predicates; RDF triples are multi-valued) adds no value. Future provenance/temporal extensions would require breaking changes to the TripleStore interface (e.g. `getAll(subject, predicate)`), whereas SubjectKeyedMapDataAccessor can be extended in-place or replaced by a richer DataAccessor implementation without interface changes.
- Interface only, no implementation — consumers bring their own. Leaves the design unproven.
- Full provenance/temporal from the start — over-scoped for #682.
**Subject identity:** The outer map key is the core object reference itself. Identity-keyed (`IdentityHashMap`) or equality-keyed (`HashMap`) depending on the core's equals/hashCode. For POJO cores, IdentityHashMap is safer (avoids equals()/hashCode() on arbitrary core objects).
**Rationale:** A basic implementation proves the multi-object dynamic store integrates with the core+dynamic proxy pattern. SubjectKeyedMapDataAccessor is simpler than a separate interface hierarchy and keeps DataAccessor as the single abstraction for property access throughout.
**Trade-offs:** Basic impl lacks provenance/temporal — consumers needing those must implement their own DataAccessor
**Sources:** Drools TripleStore/TripleImpl (reviewed and rejected as abstraction level), issue #682 scope
**Exploration:** quick
**Status:** revised — replaced TripleStore interface with SubjectKeyedMapDataAccessor; justified rejection of TripleStore; documented subject identity semantics; added proxy path scoping (single-target only, R2-01)

## D5: Core wins on duplicating properties

**Choice:** Core properties are authoritative. When a property exists on both the core class (getter) and the dynamic store, the BitSet marks it as CORE and the proxy always routes to the core getter. The dynamic store cannot shadow core properties.
**Alternatives:**
- Dynamic wins (overlay semantics) — dynamic store overrides core. More flexible but core value becomes invisible; harder to reason about.
- Configurable per-property — a `boolean overridable` field on PropertyDescriptor. Reviewed and rejected for this release: `overridable` is a routing concern (HOW dispatch works), not a type concern (WHAT properties exist). D1's principle is that routing belongs in the accessor/proxy layer, not PropertyDescriptor. A per-property routing policy is better expressed as a `RoutingPolicy` per TypeDescriptor (or as a MetaModel-level policy), if ever needed. The complexity is genuinely low, but the abstraction belongs at the wrong layer.
**Rationale:** Matches the mental model: core = fixed identity and structural properties, dynamic = extension. The core class is the authoritative source for its own properties. If you need different values, that's a different core. Proven in Drools.
**Dead-data warning:** Dynamic store entries that duplicate core properties are dead data — present but never read through the proxy. Writing to a dynamic store key that maps to a core property has no visible effect on what the proxy returns. This is not detectable from outside the proxy and is a likely source of user surprise. The spec must surface this in API documentation and error messaging. A future `RoutingPolicy.DYNAMIC_WINS` or `RoutingPolicy.PROPERTY_SPECIFIC` could unlock overlay semantics at the TypeDescriptor level without changing PropertyDescriptor.
**Trade-offs:** Dynamic store entries that duplicate core properties are silent dead data
**Sources:** Drools trait proxy — hard fields always routed to core
**Exploration:** quick
**Status:** revised — documented dead-data surprise explicitly; rejected per-property `overridable` flag (wrong abstraction layer); introduced RoutingPolicy as the correct future extension point
