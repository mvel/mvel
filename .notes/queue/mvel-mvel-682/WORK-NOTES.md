# Work Notes — #682 Core Object + Dynamic Store

## 2026-12-17 — Implementation complete

### What was done
- Full brainstorming, design spec, decision review (3 rounds, 14 issues), spec review
- 8 design decisions captured: BitSet routing table, two-reference proxy, core-wins-on-duplicates, pluggable dispatch strategy, eager castability check
- Design inspired by Drools `TraitRegistryImpl.bind()` BitSet mask pattern, without the ASM code generation
- Implementation: 8 tasks across 4 batches, all complete
  - Batch 1: AbstractTraitInvocationHandler extraction, RoutingTable, CoreDynamicProxied
  - Batch 2: CoreTraitInvocationHandler, MetaModel routing cache, TraitProxy overload
  - Batch 3: ProxiedList round-trip, SubjectKeyedMapDataAccessor, AbstractClassProxyFactory SPI
  - Batch 4: DispatchStrategy enum, ByteBuddy core+dynamic, TCK tests
- Code review: 1 critical (thread-safety race — fixed), 3 important (ByteBuddy gaps — filed), 3 minor (notes)
- 37 new tests total, 12 TCK tests in both INTERPRETED and COMPILED modes

### State
- Branch: `issue-682-core-object-dynamic`
- All tasks checked off in .plan
- Code review fixes committed
- 3 follow-up issues filed: #684 (ByteBuddy coercion), #685 (supertype properties), #686 (bare-name getters)

### What's next
- #545 (OOPath navigation syntax) is next in the queue
- LambdaMetafactory dispatch strategy is declared but unimplemented — deferred

### Must-know for next session
- The `DispatchStrategy.LAMBDA_META_FACTORY` enum value exists but throws UnsupportedOperationException if set. The JDK Proxy + BitSet default works for all use cases.
- ByteBuddy core+dynamic path (#684) lacks nested proxying and type coercion — the JDK Proxy path has both. Limited to the optional mvel3-trait-bytebuddy module.
- The diary entry at `docs/blog/2026-12-17-mdp04-core-dynamic-trait-proxy.md` discusses the design journey.
