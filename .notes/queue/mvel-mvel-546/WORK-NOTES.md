# Work Notes — mvel/mvel#546: trait-map-interface-proxy

## 2026-12-17 — Design session complete

**Status:** Design and planning complete. Implementation not started.

### What was done

- Brainstormed the trait-based meta-model system with extensive prior art research:
  - Drools traits (original inspiration)
  - Casehub neocortex traits (`Thing.as()`, `ThingProxyHandler`, `SchemaField`)
  - Casehub platform meta-model (`ModelDescriptor`, `TypeDescriptor`, `PropertyDescriptor`)
  - JavaParser meta-model (`BaseNodeMetaModel`, `PropertyMetaModel`)
  - Traits across 11 programming languages (Groovy, Kotlin, TypeScript, Python, Rust, etc.)
  - ByteBuddy as the best option for abstract class proxying
- Captured 13 design decisions in `docs/specs/issue-546-trait-map-interface-proxy/decisions.md`
- Wrote full design spec: `docs/specs/issue-546-trait-map-interface-proxy/2026-12-17-trait-map-interface-proxy-design.md`
- Ran 4-dimension standard design review (coherence, structure, robustness, cross-cutting) — 63 issues found and resolved
- Key review outcomes that changed the architecture:
  - ByteBuddy moved to optional `mvel3-trait-bytebuddy` module with `AbstractClassProxyFactory` SPI
  - `TraitProxy.create()` is single entry point — no duplicated routing
  - `TraitViewPropertyResolver implements PropertyResolver` — no scattered visitor changes
  - EvalContext resolver list changed from immutable to mutable for `withMetaModel()`
  - MetaModel check must precede `resolveClass()`/`convertToUsage()` in both interpreter and transpiler
- Wrote implementation plan: `docs/plans/2026-12-17-trait-map-interface-proxy.md` — 10 tasks, 5 batches
- Wrote diary entry

### What is next

**Start implementation** — `work continue` will pick up #546. The plan is at `docs/plans/2026-12-17-trait-map-interface-proxy.md`.

Batch 1 (Foundation): Core types, DataAccessor + built-ins, MetaModel registry
Batch 2 (Schema + Proxy): InterfaceSchemaAdapter, TraitInvocationHandler/TraitProxy, TraitViewPropertyResolver/ProxiedList
Batch 3 (Interpreter): EvalContext.withMetaModel() + interpreter cast changes
Batch 4 (Compiled + TCK): Transpiler changes, TCK tests
Batch 5 (ByteBuddy): Optional mvel3-trait-bytebuddy module

### Context the next session needs

- The user's broader vision: MVEL's meta-model should be rich enough for Casehub to migrate to. The meta-model is "the vocabulary, not the engine."
- Pluggable data types: Map, POJO, JsonObject, Casehub's Thing — all should work through DataAccessor
- The user doesn't like "don/strip" terminology — cast syntax `(Interface) value` is the primary API
- The user cares about interpreted mode as the killer feature — type-safe Java-like syntax over fully dynamic structures with zero code generation
- ByteBuddy is in an optional module because abstract class proxying is a niche case
- The MVELBuilder API needs a `.metaModel(MetaModel)` method added to thread MetaModel through the build pipeline
- `CompilerParameters` needs a `metaModel` field added
- #542 is independent but both touch `visitCastExpression` — coordinate edits
